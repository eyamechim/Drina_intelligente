package com.drina.server;

import com.drina.gateway.JmsBridge;
import com.drina.gateway.TcpGateway;
import com.drina.corba.CorbaServer;
import com.drina.jms.CapturePublisher;
import com.drina.rmi.RmiServer;

/**
 * Demarre le serveur central : registre des proprietaires, broker JMS, recepteur UDP,
 * publisher JMS, historique, service RMI et passerelle TCP pour le mobile.
 * Usage : ServerMain [portUdp]
 */
public class ServerMain {

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 9876;

        // 0. Proprietaires et drinas enregistrees
        OwnerRepository registre = OwnerRepository.chargerParDefaut();

        // 1. Le broker doit etre demarre AVANT le publisher et le pont
        EmbeddedBroker broker = new EmbeddedBroker();
        broker.start();

        // 2. Publisher JMS (ressources obtenues via JNDI)
        CapturePublisher publisher = new CapturePublisher(registre);

        // 3. Historique + service RMI (statistiques a la demande)
        CaptureStore store = new CaptureStore();
        RmiServer rmiServer = new RmiServer(store);
        rmiServer.start();

        // 3b. Service CORBA (IIOP) : memes statistiques, pour le client JavaFX
        CorbaServer corbaServer = new CorbaServer(store);
        try {
            corbaServer.start();
        } catch (Exception e) { // le reste du serveur peut demarrer, mais l'erreur reste visible
            System.err.println("[CORBA] non demarre : " + e);
            e.printStackTrace(System.err);
        }

        // 4. Passerelle TCP pour les telephones, alimentee par un abonne JMS
        TcpGateway passerelle = new TcpGateway(TcpGateway.PORT, registre, store);
        new Thread(passerelle, "tcp-gateway").start();
        JmsBridge pont = new JmsBridge(passerelle);

        // 5. Recepteur UDP : on ne garde que les captures de drinas ENREGISTREES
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

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            receiver.stop();
            passerelle.stop();
            pont.close();
            rmiServer.stop();
            corbaServer.stop();
            publisher.close();
            try {
                broker.stop();
            } catch (Exception e) {
                System.err.println("[Broker] erreur a l'arret : " + e.getMessage());
            }
        }));
    }
}
