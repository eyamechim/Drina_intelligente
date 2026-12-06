package com.drina.web;

import com.drina.gateway.JmsBridge;
import com.drina.gateway.TcpGateway;
import com.drina.jms.CapturePublisher;
import com.drina.rmi.RmiServer;
import com.drina.server.EmbeddedBroker;
import com.drina.server.UdpReceiver;

import java.nio.file.Path;

/**
 * Serveur COMPLET avec site web : demarre exactement les memes composants que ServerMain
 * (broker JMS, publisher, recepteur UDP, RMI, passerelle TCP) et y ajoute le site (HTTP).
 * ServerMain reste disponible, inchange, pour lancer le serveur sans le site.
 *
 * Usage : WebMain [portUdp] [portWeb]      Option : -Ddrina.data=dossier (defaut ./data)
 */
public class WebMain {

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 9876;
        int portWeb = args.length > 1 ? Integer.parseInt(args[1]) : WebServer.PORT_PAR_DEFAUT;

        // 0. Proprietaires et drinas (data/registry.json ; donnees de demo au premier demarrage)
        WebRegistry registre = WebRegistry.chargerParDefaut();

        // 1. Le broker doit etre demarre AVANT le publisher et les ponts
        EmbeddedBroker broker = new EmbeddedBroker();
        broker.start();

        // 2. Publisher JMS (ressources obtenues via JNDI)
        CapturePublisher publisher = new CapturePublisher(registre);

        // 3. Historique (recharge depuis data/captures.csv) + service RMI
        Path dossier = WebRegistry.dossierDonnees();
        WebCaptureStore store = new WebCaptureStore();
        store.activerPersistance(dossier.resolve("captures.csv"), id -> registre.drina(id) != null);
        RmiServer rmiServer = new RmiServer(store);
        rmiServer.start();

        // 4. Passerelle TCP (clients JavaFX / telephones), alimentee par un abonne JMS
        TcpGateway passerelle = new TcpGateway(TcpGateway.PORT, registre, store);
        new Thread(passerelle, "tcp-gateway").start();
        JmsBridge pont = new JmsBridge(passerelle);

        // 5. Site web : un AUTRE abonne JMS pousse les captures vers les navigateurs (Server-Sent Events)
        WebEventHub hubWeb = new WebEventHub(registre);
        int portEvenements = EvenementReceiver.PORT_PAR_DEFAUT;
        SimulatorManager sondes = new SimulatorManager("localhost", port, registre, portEvenements);
        // moteur d'alertes : "drina prete a recuperer" (captures) et "De3ech" (positions GPS)
        AlerteService alertes = new AlerteService(registre, store, hubWeb, sondes, dossier.resolve("alertes.jsonl"));
        WebJmsBridge pontWeb = new WebJmsBridge((ownerId, capture) -> {
            hubWeb.publier(ownerId, capture);   // 1. le poisson s'affiche en direct
            alertes.traiter(ownerId, capture);  // 2. puis le moteur d'alertes verifie le seuil
        });
        WebServer web = new WebServer(portWeb, registre, store, hubWeb, sondes, alertes);
        web.start();
        EvenementReceiver evenements = new EvenementReceiver(portEvenements, registre, alertes);
        new Thread(evenements, "udp-evenements").start();

        // 6. Recepteur UDP : on ne garde que les captures de drinas ENREGISTREES
        UdpReceiver receiver = new UdpReceiver(port);
        receiver.addListener(capture -> {
            if (registre.drina(capture.getDrinaId()) == null) {
                System.err.println("[Serveur] drina inconnue ignoree : #" + capture.getDrinaId());
                return;
            }
            System.out.println("[Serveur] capture recue : " + capture);
            store.onCapture(capture);
            publisher.onCapture(capture);
        });
        new Thread(receiver, "udp-receiver").start();

        // 7. Sondes simulees des drinas marquees "simulee" (envoient en UDP, comme SimulatorMain)
        sondes.demarrerSondesActivees(registre);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            sondes.close();
            web.stop();
            evenements.stop();
            alertes.fermer();
            receiver.stop();
            passerelle.stop();
            pont.close();
            pontWeb.close();
            rmiServer.stop();
            publisher.close();
            store.fermer();
            try {
                broker.stop();
            } catch (Exception e) {
                System.err.println("[Broker] erreur a l'arret : " + e.getMessage());
            }
        }));
    }
}
