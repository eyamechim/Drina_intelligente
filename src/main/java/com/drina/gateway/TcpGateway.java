package com.drina.gateway;

import com.drina.model.Capture;
import com.drina.model.DrinaInfo;
import com.drina.model.Owner;
import com.drina.server.CaptureStore;
import com.drina.server.OwnerRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Passerelle TCP pour les clients mobiles (Android) : plusieurs clients en parallele, un thread par client.
 *
 * Protocole : UNE ligne JSON par message, en UTF-8.
 *
 * Client -> serveur :
 *   {"cmd":"login","email":"...","password":"..."}
 *   {"cmd":"drinas"}                              liste des drinas du proprietaire connecte
 *   {"cmd":"historique","drinaId":1,"n":20}       dernieres captures d'une de SES drinas
 *   {"cmd":"logout"}
 *
 * Serveur -> client :
 *   {"type":"login","ok":true,"ownerId":1,"nom":"Ali"}   ou   {"type":"error","message":"..."}
 *   {"type":"drinas","drinas":[{"id":1,"nom":"...","latitude":..,"longitude":..,"captures":5,"poidsGrammes":2300}]}
 *   {"type":"historique","drinaId":1,"captures":[{...}]}
 *   {"type":"capture", ...}   notification poussee en direct a chaque poisson
 *
 * Un proprietaire ne recoit et ne peut consulter que les captures de SES drinas.
 */
public class TcpGateway implements Runnable {

    public static final int PORT = 9090;

    private final int port;
    private final OwnerRepository registre;
    private final CaptureStore store;
    private final ObjectMapper mapper = new ObjectMapper();
    private final ExecutorService pool = Executors.newCachedThreadPool();
    /** ownerId -> sessions connectees de ce proprietaire (il peut avoir plusieurs appareils). */
    private final Map<Integer, List<ClientSession>> sessions = new ConcurrentHashMap<>();
    private volatile boolean running = true;
    private ServerSocket serverSocket;

    public TcpGateway(int port, OwnerRepository registre, CaptureStore store) {
        this.port = port;
        this.registre = registre;
        this.store = store;
    }

    @Override
    public void run() {
        try {
            serverSocket = new ServerSocket(port);
            System.out.println("[Passerelle] en ecoute TCP sur le port " + port);
            while (running) {
                Socket socket = serverSocket.accept();
                pool.execute(new ClientSession(socket));
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[Passerelle] erreur : " + e.getMessage());
            } // sinon : arret volontaire
        }
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // arret
        }
        for (List<ClientSession> liste : sessions.values()) {
            for (ClientSession s : liste) {
                s.fermer();
            }
        }
        pool.shutdownNow();
    }

    /** Appelee par le pont JMS : pousse la notification aux appareils connectes du proprietaire. */
    public void diffuserCapture(int ownerId, Capture capture) {
        List<ClientSession> liste = sessions.get(ownerId);
        if (liste == null) {
            return;
        }
        ObjectNode message = capturesJson(capture);
        message.put("type", "capture");
        for (ClientSession s : liste) {
            if (!s.envoyer(message)) {
                s.fermer();
            }
        }
    }

    private ObjectNode capturesJson(Capture c) {
        DrinaInfo drina = registre.drina(c.getDrinaId());
        ObjectNode n = mapper.createObjectNode();
        n.put("drinaId", c.getDrinaId());
        n.put("drinaNom", drina != null ? drina.getNom() : "?");
        n.put("espece", c.getEspece().getLabel());
        n.put("poidsGrammes", c.getPoidsGrammes());
        n.put("timestamp", c.getTimestamp());
        n.put("rare", c.getEspece().isRare());
        return n;
    }

    private ObjectNode erreur(String message) {
        ObjectNode n = mapper.createObjectNode();
        n.put("type", "error");
        n.put("message", message);
        return n;
    }

    // ------------------------------------------------------------------ une connexion client

    private class ClientSession implements Runnable {

        private final Socket socket;
        private PrintWriter out;
        private volatile Owner owner; // null tant que non authentifie

        ClientSession(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try {
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                String ligne;
                while ((ligne = in.readLine()) != null) {
                    traiter(ligne);
                }
            } catch (IOException e) {
                // connexion coupee par le client
            } finally {
                fermer();
            }
        }

        private void traiter(String ligne) {
            JsonNode requete;
            try {
                requete = mapper.readTree(ligne);
            } catch (IOException e) {
                envoyer(erreur("Requete invalide"));
                return;
            }
            String cmd = requete.path("cmd").asText("");

            if ("login".equals(cmd)) {
                login(requete);
                return;
            }
            if (owner == null) {
                envoyer(erreur("Non authentifie"));
                return;
            }
            switch (cmd) {
                case "drinas":
                    envoyerListeDrinas();
                    break;
                case "historique":
                    envoyerHistorique(requete);
                    break;
                case "logout":
                    fermer();
                    break;
                default:
                    envoyer(erreur("Commande inconnue : " + cmd));
            }
        }

        private void login(JsonNode requete) {
            Owner trouve = registre.authentifier(
                    requete.path("email").asText(""), requete.path("password").asText(""));
            if (trouve == null) {
                try {
                    Thread.sleep(1000); // ralentit les essais de mots de passe
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                ObjectNode n = mapper.createObjectNode();
                n.put("type", "login");
                n.put("ok", false);
                n.put("message", "Email ou mot de passe incorrect");
                envoyer(n);
                return;
            }
            owner = trouve;
            sessions.computeIfAbsent(trouve.getId(), k -> new CopyOnWriteArrayList<>()).add(this);
            ObjectNode n = mapper.createObjectNode();
            n.put("type", "login");
            n.put("ok", true);
            n.put("ownerId", trouve.getId());
            n.put("nom", trouve.getNom());
            envoyer(n);
            System.out.println("[Passerelle] " + trouve.getNom() + " connecte");
        }

        private void envoyerListeDrinas() {
            ObjectNode reponse = mapper.createObjectNode();
            reponse.put("type", "drinas");
            ArrayNode tableau = reponse.putArray("drinas");
            for (DrinaInfo d : registre.drinasDe(owner.getId())) {
                ObjectNode o = tableau.addObject();
                o.put("id", d.getId());
                o.put("nom", d.getNom());
                o.put("latitude", d.getLatitude());
                o.put("longitude", d.getLongitude());
                o.put("captures", store.compter(d.getId()));
                o.put("poidsGrammes", store.poidsTotal(d.getId()));
            }
            envoyer(reponse);
        }

        private void envoyerHistorique(JsonNode requete) {
            int drinaId = requete.path("drinaId").asInt(-1);
            int n = Math.max(1, Math.min(requete.path("n").asInt(20), 100));
            DrinaInfo drina = registre.drina(drinaId);
            if (drina == null || drina.getOwnerId() != owner.getId()) {
                // meme message si la drina n'existe pas ou appartient a quelqu'un d'autre
                envoyer(erreur("Drina inconnue"));
                return;
            }
            ObjectNode reponse = mapper.createObjectNode();
            reponse.put("type", "historique");
            reponse.put("drinaId", drinaId);
            ArrayNode tableau = reponse.putArray("captures");
            for (Capture c : store.dernieresDeDrina(drinaId, n)) {
                tableau.add(capturesJson(c));
            }
            envoyer(reponse);
        }

        /** synchronized : le thread du client et le thread JMS peuvent ecrire en meme temps. */
        synchronized boolean envoyer(ObjectNode message) {
            if (out == null) {
                return false;
            }
            out.println(message.toString());
            return !out.checkError();
        }

        void fermer() {
            Owner o = owner;
            if (o != null) {
                List<ClientSession> liste = sessions.get(o.getId());
                if (liste != null) {
                    liste.remove(this);
                }
            }
            try {
                socket.close();
            } catch (IOException ignored) {
                // deja ferme
            }
        }
    }
}
