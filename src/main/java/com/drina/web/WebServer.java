package com.drina.web;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Serveur web du projet (HTTP, port 8080 par defaut) : sert le site (/) et l'API REST (/api).
 * Utilise le serveur HTTP integre au JDK : aucune dependance supplementaire.
 * Un thread par requete (les connexions temps reel SSE en gardent un chacune).
 */
public class WebServer {

    public static final int PORT_PAR_DEFAUT = 8080;

    private final HttpServer http;
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "web-http");
        t.setDaemon(true);
        return t;
    });

    public WebServer(int port, WebRegistry registre, WebCaptureStore store, WebEventHub hub,
                     SimulatorManager sondes, AlerteService alertes) throws IOException {
        String adresse = System.getProperty("drina.web.bind", "0.0.0.0");
        http = HttpServer.create(new InetSocketAddress(adresse, port), 0);
        http.createContext("/api", new ApiHandler(registre, store, hub, sondes, new SessionManager(), alertes));
        http.createContext("/", new StaticHandler());
        http.setExecutor(pool);
    }

    public void start() {
        http.start();
        System.out.println("[Web] site disponible sur http://localhost:" + http.getAddress().getPort());
    }

    public void stop() {
        http.stop(0);
        pool.shutdownNow();
    }
}
