package com.drina.web;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;

/** Sert les fichiers du site (HTML, CSS, JS, images) depuis le dossier "web" du classpath. */
public class StaticHandler implements HttpHandler {

    private static final String RACINE = "/web";

    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "svg", "image/svg+xml",
            "png", "image/png",
            "jpg", "image/jpeg",
            "ico", "image/x-icon",
            "json", "application/json; charset=utf-8",
            "webmanifest", "application/manifest+json");

    /** Polices et styles Google Fonts, cartes Leaflet/OpenStreetMap : seules ressources externes autorisees. */
    private static final String CSP = "default-src 'self'; "
            + "script-src 'self' https://unpkg.com; "
            + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com https://unpkg.com; "
            + "font-src https://fonts.gstatic.com; "
            + "img-src 'self' data: https://*.tile.openstreetmap.org https://unpkg.com; "
            + "connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'";

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            if (!ex.getRequestMethod().equals("GET") && !ex.getRequestMethod().equals("HEAD")) {
                ex.sendResponseHeaders(405, -1);
                return;
            }
            String chemin = ex.getRequestURI().getPath();
            if (chemin.equals("/")) {
                chemin = "/index.html";
            }
            // pas de "..", pas de "\" : on ne sort jamais du dossier web
            if (chemin.contains("..") || chemin.contains("\\") || chemin.contains("//") || chemin.contains("\0")) {
                ex.sendResponseHeaders(400, -1);
                return;
            }
            byte[] octets;
            try (InputStream in = StaticHandler.class.getResourceAsStream(RACINE + chemin)) {
                if (in == null) {
                    envoyer404(ex);
                    return;
                }
                octets = in.readAllBytes();
            }
            int point = chemin.lastIndexOf('.');
            String ext = point >= 0 ? chemin.substring(point + 1).toLowerCase() : "";
            String type = TYPES.get(ext);
            if (type == null) {
                envoyer404(ex);
                return;
            }
            Headers h = ex.getResponseHeaders();
            ApiHandler.entetesSecurite(h);
            h.set("Content-Type", type);
            h.set("Cache-Control", "no-cache");
            if (ext.equals("html")) {
                h.set("Content-Security-Policy", CSP);
            }
            boolean tete = ex.getRequestMethod().equals("HEAD");
            ex.sendResponseHeaders(200, tete ? -1 : octets.length);
            if (!tete) {
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(octets);
                }
            }
        } finally {
            ex.close();
        }
    }

    private static void envoyer404(HttpExchange ex) throws IOException {
        byte[] octets = "Page introuvable".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(404, octets.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(octets);
        }
    }
}
