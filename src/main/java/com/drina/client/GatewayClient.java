package com.drina.client;

import com.drina.gateway.TcpGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Client TCP de la passerelle (protocole : une ligne JSON par message, voir TcpGateway).
 * Meme principe que l'application mobile : login, liste des drinas, historique, notifications poussees.
 *
 * Reseau : login sur le thread de l'appelant (un SwingWorker), lecture sur un thread dedie,
 * ecriture sur un executor : l'interface n'attend jamais le reseau.
 * Les listeners sont appeles via l'Executor fourni (thread JavaFX).
 */
public class GatewayClient {

    public interface Listener {
        void onMessage(JsonNode message);

        void onDisconnected();
    }

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService ecriture = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "gateway-ecriture");
        t.setDaemon(true);
        return t;
    });

    /** Thread sur lequel les listeners sont appeles : Platform::runLater pour JavaFX. */
    private final Executor ui;

    private Socket socket;
    private PrintWriter out;
    private volatile boolean connected = false;

    public GatewayClient(Executor ui) {
        this.ui = ui;
    }

    /** Se connecte et s'authentifie. A appeler HORS du thread JavaFX. Retourne la reponse du serveur. */
    public JsonNode login(String hote, String email, String motDePasse) throws IOException {
        Socket s = new Socket();
        s.connect(new InetSocketAddress(hote, TcpGateway.PORT), 5000);
        s.setSoTimeout(8000); // pas d'attente infinie pendant le login
        PrintWriter w = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
        BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));

        ObjectNode requete = mapper.createObjectNode();
        requete.put("cmd", "login");
        requete.put("email", email);
        requete.put("password", motDePasse);
        w.println(requete.toString());

        String ligne = r.readLine();
        if (ligne == null) {
            s.close();
            throw new IOException("connexion fermee par le serveur");
        }
        JsonNode reponse = mapper.readTree(ligne);
        if (reponse.path("ok").asBoolean(false)) {
            s.setSoTimeout(0); // ensuite on attend les notifications sans limite de temps
            synchronized (this) {
                socket = s;
                out = w;
            }
            connected = true;
            demarrerLecture(r);
        } else {
            s.close();
        }
        return reponse;
    }

    private void demarrerLecture(final BufferedReader lecteur) {
        Thread t = new Thread(() -> {
            try {
                String ligne;
                while ((ligne = lecteur.readLine()) != null) {
                    try {
                        final JsonNode message = mapper.readTree(ligne);
                        ui.execute(() -> {
                            for (Listener l : listeners) {
                                l.onMessage(message);
                            }
                        });
                    } catch (IOException e) {
                        // ligne invalide : ignoree
                    }
                }
            } catch (IOException e) {
                // connexion coupee
            } finally {
                if (connected) { // coupure NON voulue
                    connected = false;
                    ui.execute(() -> {
                        for (Listener l : listeners) {
                            l.onDisconnected();
                        }
                    });
                }
            }
        }, "gateway-lecture");
        t.setDaemon(true);
        t.start();
    }

    public void demanderDrinas() {
        ObjectNode requete = mapper.createObjectNode();
        requete.put("cmd", "drinas");
        envoyer(requete);
    }

    public void demanderHistorique(int drinaId, int n) {
        ObjectNode requete = mapper.createObjectNode();
        requete.put("cmd", "historique");
        requete.put("drinaId", drinaId);
        requete.put("n", n);
        envoyer(requete);
    }

    private void envoyer(final ObjectNode requete) {
        ecriture.execute(() -> {
            PrintWriter w;
            synchronized (GatewayClient.this) {
                w = out;
            }
            if (w != null) {
                w.println(requete.toString());
            }
        });
    }

    /** Deconnexion volontaire (pas de callback onDisconnected). */
    public synchronized void close() {
        connected = false;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // deja ferme
            }
        }
        socket = null;
        out = null;
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public static String formater(JsonNode c) {
        String heure = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(c.path("timestamp").asLong()));
        String texte = "[" + heure + "] " + c.path("drinaNom").asText() + " : " + c.path("espece").asText()
                + " (" + c.path("poidsGrammes").asInt() + " g)";
        if (c.path("rare").asBoolean(false)) {
            texte += "  ** ESPECE RARE **";
        }
        return texte;
    }
}
