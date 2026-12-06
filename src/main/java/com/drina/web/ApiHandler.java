package com.drina.web;

import com.drina.model.Capture;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * API REST du site web (tout est en JSON, sous /api).
 * Le site ne parle jamais directement au simulateur ni au broker : il passe par ce handler, qui
 * s'appuie sur les memes objets que le reste du serveur (registre, historique CaptureStore, sondes)
 * et recoit les captures en direct via le pont JMS (WebEventHub).
 *
 * Securite : sessions par cookie HttpOnly + SameSite=Strict, en-tete X-Drina-Client obligatoire pour toute
 * requete qui modifie des donnees (protection CSRF), limitation des essais de connexion, et
 * chaque utilisateur n'accede qu'a SES drinas (une drina d'un autre = "introuvable").
 */
public class ApiHandler implements HttpHandler {

    static final String COOKIE = "drina_session";
    private static final long HEURE_MS = 3_600_000L;
    private static final int MAX_CORPS = 16 * 1024;

    private final WebRegistry registre;
    private final WebCaptureStore store;
    private final WebEventHub hub;
    private final SimulatorManager sondes;
    private final SessionManager sessions;
    private final AlerteService alertes;
    private final RateLimiter limiteur = new RateLimiter();

    private ObjectNode cachePublic;
    private long cachePublicLe;

    public ApiHandler(WebRegistry registre, WebCaptureStore store, WebEventHub hub,
                      SimulatorManager sondes, SessionManager sessions, AlerteService alertes) {
        this.alertes = alertes;
        this.registre = registre;
        this.store = store;
        this.hub = hub;
        this.sondes = sondes;
        this.sessions = sessions;
    }

    // ------------------------------------------------------------------ routage

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            dispatch(ex);
        } catch (RegistryException e) {
            envoyerErreur(ex, e.getStatus(), e.getMessage());
        } catch (Exception e) {
            System.err.println("[Web] erreur sur " + ex.getRequestMethod() + " " + ex.getRequestURI().getPath()
                    + " : " + e);
            envoyerErreur(ex, 500, "Erreur interne du serveur.");
        } finally {
            ex.close();
        }
    }

    private void dispatch(HttpExchange ex) throws Exception {
        String methode = ex.getRequestMethod();
        String chemin = ex.getRequestURI().getPath();
        String reste = chemin.length() > 5 ? chemin.substring(5) : ""; // apres "/api/"
        if (reste.startsWith("/")) {
            reste = reste.substring(1);
        }
        String[] seg = reste.isEmpty() ? new String[0] : reste.split("/");

        if (!methode.equals("GET")) {
            // Un formulaire d'un autre site ne peut pas ajouter cet en-tete : protection CSRF
            if (ex.getRequestHeaders().getFirst("X-Drina-Client") == null) {
                throw new RegistryException(403, "Requete refusee.");
            }
        }
        if (seg.length == 0) {
            throw new RegistryException(404, "Ressource introuvable.");
        }

        switch (seg[0]) {
            case "public":
                if (seg.length == 2 && seg[1].equals("stats")) {
                    exiger(methode, "GET");
                    envoyer(ex, 200, statsPubliques());
                    return;
                }
                break;
            case "especes":
                exiger(methode, "GET");
                envoyer(ex, 200, JsonViews.catalogueEspeces());
                return;
            case "auth":
                if (seg.length == 2) {
                    routeAuth(ex, methode, seg[1]);
                    return;
                }
                break;
            case "dashboard":
                exiger(methode, "GET");
                envoyer(ex, 200, tableauDeBord(connecte(ex)));
                return;
            case "events":
                exiger(methode, "GET");
                flux(ex, connecte(ex));
                return;
            case "alertes":
                exiger(methode, "GET");
                envoyer(ex, 200, alertes.dernieres(connecte(ex), 50));
                return;
            case "drinas":
                routeDrinas(ex, methode, seg);
                return;
            default:
                break;
        }
        throw new RegistryException(404, "Ressource introuvable.");
    }

    private void routeAuth(HttpExchange ex, String methode, String action) throws IOException {
        switch (action) {
            case "register":
                exiger(methode, "POST");
                inscription(ex);
                return;
            case "login":
                exiger(methode, "POST");
                connexion(ex);
                return;
            case "logout":
                exiger(methode, "POST");
                sessions.detruire(jetonSession(ex));
                ex.getResponseHeaders().add("Set-Cookie", cookie(ex, "", 0));
                envoyer(ex, 200, ok());
                return;
            case "me": {
                int ownerId = connecte(ex);
                if (methode.equals("GET")) {
                    envoyer(ex, 200, profil(ownerId));
                } else if (methode.equals("PUT")) {
                    Compte o = registre.modifierNom(ownerId, texte(corps(ex), "nom"));
                    envoyer(ex, 200, JsonViews.owner(o));
                } else {
                    throw new RegistryException(405, "Methode non autorisee.");
                }
                return;
            }
            case "password": {
                exiger(methode, "POST");
                int ownerId = connecte(ex);
                JsonNode c = corps(ex);
                registre.changerMotDePasse(ownerId, texte(c, "actuel"), texte(c, "nouveau"));
                envoyer(ex, 200, ok());
                return;
            }
            default:
                throw new RegistryException(404, "Ressource introuvable.");
        }
    }

    private void routeDrinas(HttpExchange ex, String methode, String[] seg) throws Exception {
        int ownerId = connecte(ex);
        if (seg.length == 1) {
            if (methode.equals("GET")) {
                envoyer(ex, 200, listeDrinas(ownerId));
            } else if (methode.equals("POST")) {
                creerDrina(ex, ownerId);
            } else {
                throw new RegistryException(405, "Methode non autorisee.");
            }
            return;
        }
        DrinaWeb drina = possedee(ownerId, seg[1]);
        if (seg.length == 2) {
            switch (methode) {
                case "GET":
                    envoyer(ex, 200, detailDrina(drina));
                    return;
                case "PUT":
                    modifierDrina(ex, ownerId, drina);
                    return;
                case "DELETE":
                    sondes.arreter(drina.getId());
                    registre.supprimerDrina(drina.getId());
                    store.supprimerHistorique(drina.getId());
                    alertes.oublier(drina.getId());
                    envoyer(ex, 200, ok());
                    return;
                default:
                    throw new RegistryException(405, "Methode non autorisee.");
            }
        }
        if (seg.length == 3) {
            switch (seg[2]) {
                case "simulation": {
                    exiger(methode, "POST");
                    JsonNode actif = corps(ex).path("actif");
                    if (!actif.isBoolean()) {
                        throw new RegistryException(400, "Champ 'actif' (vrai/faux) requis.");
                    }
                    DrinaWeb maj = registre.definirSimulation(drina.getId(), actif.asBoolean());
                    sondes.synchroniser(maj);
                    envoyer(ex, 200, detailDrina(maj));
                    return;
                }
                case "captures": {
                    exiger(methode, "GET");
                    int limite = entier(requeteParametres(ex).get("limite"), 50, 1, 500);
                    ArrayNode a = JsonViews.MAPPER.createArrayNode();
                    for (Capture c : store.historiqueDrina(drina.getId(), limite)) {
                        a.add(JsonViews.capture(c, drina));
                    }
                    envoyer(ex, 200, a);
                    return;
                }
                case "recuperation": {
                    exiger(methode, "POST");
                    ObjectNode bilan = alertes.recuperer(drina);
                    ObjectNode n = detailDrina(registre.drinaWeb(drina.getId()));
                    n.set("bilan", bilan);
                    envoyer(ex, 200, n);
                    return;
                }
                case "de3ech": {
                    exiger(methode, "POST");
                    ObjectNode bilan = alertes.retirerDe3ech(drina);
                    ObjectNode n = detailDrina(registre.drinaWeb(drina.getId()));
                    n.set("bilan", bilan);
                    envoyer(ex, 200, n);
                    return;
                }
                case "scenario": {
                    exiger(methode, "POST");
                    lancerScenario(ex, drina);
                    return;
                }
                case "export.csv":
                    exiger(methode, "GET");
                    exporterCsv(ex, drina);
                    return;
                default:
                    break;
            }
        }
        throw new RegistryException(404, "Ressource introuvable.");
    }

    // ------------------------------------------------------------------ comptes

    private void inscription(HttpExchange ex) throws IOException {
        String ip = adresse(ex);
        if (limiteur.atteint("inscription|" + ip, 10, HEURE_MS)) {
            throw new RegistryException(429, "Trop d'inscriptions depuis cette adresse. Reessayez plus tard.");
        }
        limiteur.enregistrer("inscription|" + ip, HEURE_MS);
        JsonNode c = corps(ex);
        Compte o = registre.inscrire(texte(c, "nom"), texte(c, "email"), texte(c, "password"));
        ouvrirSession(ex, o);
        envoyer(ex, 201, JsonViews.owner(o));
    }

    private void connexion(HttpExchange ex) throws IOException {
        JsonNode c = corps(ex);
        String email = texte(c, "email").trim().toLowerCase(Locale.ROOT);
        String cle = "connexion|" + adresse(ex) + "|" + email;
        if (limiteur.atteint(cle, 5, 10 * 60_000L)) {
            throw new RegistryException(429, "Trop de tentatives. Reessayez dans quelques minutes.");
        }
        Compte o = registre.connecter(email, texte(c, "password"));
        if (o == null) {
            limiteur.enregistrer(cle, 10 * 60_000L);
            try {
                Thread.sleep(700); // ralentit les essais de mots de passe
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw new RegistryException(401, "Email ou mot de passe incorrect.");
        }
        limiteur.oublier(cle);
        ouvrirSession(ex, o);
        envoyer(ex, 200, JsonViews.owner(o));
    }

    private void ouvrirSession(HttpExchange ex, Compte o) {
        String jeton = sessions.creer(o.getId());
        ex.getResponseHeaders().add("Set-Cookie", cookie(ex, jeton, SessionManager.DUREE_MS / 1000));
    }

    private static String cookie(HttpExchange ex, String valeur, long maxAgeSecondes) {
        boolean https = "https".equalsIgnoreCase(ex.getRequestHeaders().getFirst("X-Forwarded-Proto"));
        return COOKIE + "=" + valeur + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + maxAgeSecondes
                + (https ? "; Secure" : "");
    }

    private String jetonSession(HttpExchange ex) {
        String entete = ex.getRequestHeaders().getFirst("Cookie");
        if (entete == null) {
            return null;
        }
        for (String part : entete.split(";")) {
            String p = part.trim();
            if (p.startsWith(COOKIE + "=")) {
                return p.substring(COOKIE.length() + 1);
            }
        }
        return null;
    }

    /** Identifiant du proprietaire connecte, ou erreur 401. */
    private int connecte(HttpExchange ex) {
        Integer id = sessions.ownerId(jetonSession(ex));
        if (id == null || registre.compte(id) == null) {
            throw new RegistryException(401, "Connexion requise.");
        }
        return id;
    }

    private ObjectNode profil(int ownerId) {
        ObjectNode n = JsonViews.owner(registre.compte(ownerId));
        n.put("nombreDrinas", registre.drinasWebDe(ownerId).size());
        n.put("maxDrinas", WebRegistry.MAX_DRINAS_PAR_PROPRIETAIRE);
        return n;
    }

    // ------------------------------------------------------------------ drinas

    private DrinaWeb possedee(int ownerId, String idTexte) {
        DrinaWeb d = null;
        try {
            d = registre.drinaWeb(Integer.parseInt(idTexte));
        } catch (NumberFormatException ignored) {
            // id non numerique : traite comme introuvable
        }
        // meme reponse si la drina n'existe pas ou appartient a quelqu'un d'autre
        if (d == null || d.getOwnerId() != ownerId) {
            throw new RegistryException(404, "Drina introuvable.");
        }
        return d;
    }

    private ArrayNode listeDrinas(int ownerId) {
        long now = System.currentTimeMillis();
        ArrayNode a = JsonViews.MAPPER.createArrayNode();
        for (DrinaWeb d : registre.drinasWebDe(ownerId)) {
            a.add(resumeDrina(d, now));
        }
        return a;
    }

    private ObjectNode resumeDrina(DrinaWeb d, long now) {
        WebCaptureStore.Resume r = store.resume(Set.of(d.getId()), now, d.getRecuperationLe());
        return enrichir(JsonViews.drinaResume(d, r, sondes.estActive(d.getId()), now), d, r);
    }

    /** Ajoute a la fiche d'une drina : seuil d'alerte, remplissage du cycle en cours, etat "prete", De3ech present ou non. */
    private ObjectNode enrichir(ObjectNode n, DrinaWeb d, WebCaptureStore.Resume r) {
        n.put("seuil", d.getSeuil());
        n.put("remplissage", r.cycleNombre);
        n.put("remplissagePoids", r.cyclePoids);
        n.put("remplissageRares", r.cycleRares);
        n.put("prete", d.isPrete());
        n.put("sondeRapide", sondes.estRapide(d.getId()));
        n.put("recuperationLe", d.getRecuperationLe());
        if (d.isPrete()) {
            n.put("alerteLe", d.getAlerteLe());
        } else {
            n.putNull("alerteLe");
        }
        AlerteService.Position p = alertes.position(d.getId());
        if (p == null) {
            n.putNull("position");
        } else {
            ObjectNode pos = n.putObject("position");
            pos.put("latitude", p.latitude);
            pos.put("longitude", p.longitude);
            pos.put("timestamp", p.timestamp);
            pos.put("ecartMetres", Math.round(p.ecartMetres));
            pos.put("deplacee", p.deplacee());
        }
        AlerteService.De3echPresent de3 = alertes.de3echDe(d.getId());
        if (de3 == null) {
            n.putNull("de3ech");
        } else {
            ObjectNode o = n.putObject("de3ech");
            o.put("depuis", de3.depuis);
            o.put("poidsGrammes", de3.poidsGrammes);
            o.put("rappels", de3.getRappels());
            o.put("poissonsEnDanger", r.cycleNombre);
        }
        return n;
    }

    /**
     * Scenarios de demonstration (a travers le VRAI circuit de traitement) :
     *  - "prete"  : la sonde passe en mode rapide, les poissons arrivent et la drina atteint son seuil
     *  - "de3ech" : la sonde detecte un De3ech (poisson predateur) qui entre dans la drina
     *  - "msiba"  : la sonde GPS signale la drina loin de sa place (deplacement ou vol)
     */
    private void lancerScenario(HttpExchange ex, DrinaWeb drina) throws IOException {
        String type = texte(corps(ex), "type");
        if ("prete".equals(type)) {
            if (drina.isPrete()) {
                throw new RegistryException(409, "Cette drina est deja prete : recuperez-la d'abord pour relancer le scenario.");
            }
            DrinaWeb d = drina.isSimulee() ? drina : registre.definirSimulation(drina.getId(), true);
            sondes.synchroniser(d);
            sondes.accelerer(d.getId());
        } else if ("de3ech".equals(type)) {
            sondes.simulerDe3ech(drina.getId());
        } else if ("msiba".equals(type)) {
            sondes.simulerMsiba(drina.getId());
        } else {
            throw new RegistryException(400, "Scenario inconnu.");
        }
        envoyer(ex, 202, detailDrina(registre.drinaWeb(drina.getId())));
    }

    private void creerDrina(HttpExchange ex, int ownerId) throws IOException {
        JsonNode c = corps(ex);
        double lat = nombre(c, "latitude");
        double lon = nombre(c, "longitude");
        JsonNode sim = c.path("simulee");
        DrinaWeb d = registre.creerDrina(ownerId, texte(c, "nom"), texte(c, "description"), lat, lon,
                texte(c, "couleur"), texte(c, "materiau"), !sim.isBoolean() || sim.asBoolean(), seuil(c));
        sondes.synchroniser(d);
        ObjectNode n = detailDrina(d);
        avertirSiProche(n, ownerId, d);
        envoyer(ex, 201, n);
    }

    private void modifierDrina(HttpExchange ex, int ownerId, DrinaWeb drina) throws IOException {
        JsonNode c = corps(ex);
        DrinaWeb d = registre.modifierDrina(drina.getId(), texte(c, "nom"), texte(c, "description"),
                nombre(c, "latitude"), nombre(c, "longitude"), texte(c, "couleur"), texte(c, "materiau"), seuil(c));
        alertes.evaluer(d.getId());
        d = registre.drinaWeb(d.getId());
        ObjectNode n = detailDrina(d);
        avertirSiProche(n, ownerId, d);
        envoyer(ex, 200, n);
    }

    private static int seuil(JsonNode c) {
        JsonNode v = c.path("seuil");
        if (v.isMissingNode() || v.isNull()) {
            return DrinaWeb.SEUIL_PAR_DEFAUT;
        }
        if (!v.isInt()) {
            throw new RegistryException(400, "Le seuil d'alerte doit etre un nombre entier.");
        }
        return v.asInt();
    }

    private void avertirSiProche(ObjectNode n, int ownerId, DrinaWeb d) {
        double dist = registre.distanceDrinaProcheMetres(ownerId, d.getId(), d.getLatitude(), d.getLongitude());
        if (dist < 100) {
            n.put("avertissement", "Cette drina est a moins de 100 m d'une autre de vos drinas ("
                    + Math.round(dist) + " m) : risque de confusion.");
        }
    }

    /** Fiche complete d'une drina : informations, etat, statistiques, historique recent. */
    private ObjectNode detailDrina(DrinaWeb d) {
        long now = System.currentTimeMillis();
        WebCaptureStore.Resume r = store.resume(Set.of(d.getId()), now, d.getRecuperationLe());
        ObjectNode n = enrichir(JsonViews.drinaResume(d, r, sondes.estActive(d.getId()), now), d, r);
        n.put("poidsMoyenGrammes", r.poidsMoyenGrammes());
        n.put("dernieres24h", r.dernieres24h);
        n.set("especes", JsonViews.especes(r));
        n.set("heures", JsonViews.tranches(r.heures));
        n.set("jours", JsonViews.tranches(r.jours));
        ArrayNode recentes = n.putArray("recentes");
        for (Capture c : store.historiqueDrina(d.getId(), 30)) {
            recentes.add(JsonViews.capture(c, d));
        }
        return n;
    }

    private void exporterCsv(HttpExchange ex, DrinaWeb drina) throws IOException {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        StringBuilder sb = new StringBuilder("date_heure;espece;poids_grammes;espece_rare\n");
        List<Capture> captures = store.historiqueDrina(drina.getId(), Integer.MAX_VALUE);
        for (int i = captures.size() - 1; i >= 0; i--) { // du plus ancien au plus recent
            Capture c = captures.get(i);
            sb.append(f.format(new Date(c.getTimestamp()))).append(';')
                    .append(c.getEspece().getLabel()).append(';')
                    .append(c.getPoidsGrammes()).append(';')
                    .append(c.getEspece().isRare() ? "oui" : "non").append('\n');
        }
        byte[] octets = ("﻿" + sb).getBytes(StandardCharsets.UTF_8); // BOM : Excel lit bien les accents
        Headers h = ex.getResponseHeaders();
        entetesSecurite(h);
        h.set("Content-Type", "text/csv; charset=utf-8");
        h.set("Content-Disposition", "attachment; filename=\"drina-" + drina.getId() + "-captures.csv\"");
        ex.sendResponseHeaders(200, octets.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(octets);
        }
    }

    // ------------------------------------------------------------------ tableau de bord

    private ObjectNode tableauDeBord(int ownerId) {
        long now = System.currentTimeMillis();
        List<DrinaWeb> mes = registre.drinasWebDe(ownerId);
        Set<Integer> ids = new HashSet<>();
        for (DrinaWeb d : mes) {
            ids.add(d.getId());
        }
        WebCaptureStore.Resume r = store.resume(ids, now);

        ObjectNode out = JsonViews.MAPPER.createObjectNode();
        ArrayNode drinas = out.putArray("drinas");
        int enLigne = 0;
        for (DrinaWeb d : mes) {
            ObjectNode n = resumeDrina(d, now);
            if ("en_ligne".equals(n.path("etat").asText())) {
                enLigne++;
            }
            drinas.add(n);
        }
        ObjectNode t = out.putObject("totaux");
        t.put("drinas", mes.size());
        t.put("enLigne", enLigne);
        t.put("captures", r.total);
        t.put("poidsGrammes", r.poidsGrammes);
        t.put("rares", r.rares);
        t.put("poidsMoyenGrammes", r.poidsMoyenGrammes());
        t.put("dernieres24h", r.dernieres24h);
        t.put("derniereHeure", r.derniereHeure);
        out.set("especes", JsonViews.especes(r));
        out.set("heures", JsonViews.tranches(r.heures));
        out.set("jours", JsonViews.tranches(r.jours));
        ArrayNode recentes = out.putArray("recentes");
        for (Capture c : store.historiqueDe(ids, 25)) {
            recentes.add(JsonViews.capture(c, registre.drinaWeb(c.getDrinaId())));
        }
        return out;
    }

    /** Chiffres anonymes de la page d'accueil (aucune donnee personnelle). Mis en cache 3 secondes. */
    private synchronized ObjectNode statsPubliques() {
        long now = System.currentTimeMillis();
        if (cachePublic != null && now - cachePublicLe < 3000) {
            return cachePublic;
        }
        Set<Integer> ids = new HashSet<>();
        int sondesActives = 0;
        for (DrinaWeb d : registre.toutesLesDrinasWeb()) {
            ids.add(d.getId());
            if (sondes.estActive(d.getId())) {
                sondesActives++;
            }
        }
        WebCaptureStore.Resume r = store.resume(ids, now);
        ObjectNode n = JsonViews.MAPPER.createObjectNode();
        n.put("proprietaires", registre.nombreProprietaires());
        n.put("drinas", ids.size());
        n.put("sondesActives", sondesActives);
        n.put("captures", r.total);
        n.put("poidsGrammes", r.poidsGrammes);
        n.put("rares", r.rares);
        n.put("dernieres24h", r.dernieres24h);
        n.set("especes", JsonViews.especes(r));
        ArrayNode recentes = n.putArray("recentes"); // anonymes : espece, poids, heure
        for (Capture c : store.historiqueDe(ids, 8)) {
            ObjectNode e = recentes.addObject();
            e.put("espece", c.getEspece().name());
            e.put("especeLabel", c.getEspece().getLabel());
            e.put("poidsGrammes", c.getPoidsGrammes());
            e.put("timestamp", c.getTimestamp());
            e.put("rare", c.getEspece().isRare());
        }
        cachePublic = n;
        cachePublicLe = now;
        return n;
    }

    // ------------------------------------------------------------------ temps reel (Server-Sent Events)

    private void flux(HttpExchange ex, int ownerId) throws IOException {
        Headers h = ex.getResponseHeaders();
        entetesSecurite(h);
        h.set("Content-Type", "text/event-stream; charset=utf-8");
        h.set("Cache-Control", "no-cache");
        h.set("X-Accel-Buffering", "no");
        ex.sendResponseHeaders(200, 0); // reponse "chunked" qui reste ouverte
        WebEventHub.Abonnement abo = hub.abonner(ownerId);
        try (OutputStream os = ex.getResponseBody()) {
            os.write("retry: 3000\n: connecte\n\n".getBytes(StandardCharsets.UTF_8));
            os.flush();
            while (true) {
                String message = abo.file().poll(15, TimeUnit.SECONDS);
                String bloc = message == null
                        ? ": ping\n\n"          // maintient la connexion et detecte les deconnexions
                        : message;              // bloc SSE complet (event: capture ou event: alerte)
                os.write(bloc.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        } catch (IOException e) {
            // le navigateur a ferme l'onglet : normal
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            hub.desabonner(abo);
        }
    }

    // ------------------------------------------------------------------ utilitaires HTTP / JSON

    private static void exiger(String methode, String attendue) {
        if (!attendue.equals(methode)) {
            throw new RegistryException(405, "Methode non autorisee.");
        }
    }

    private static String adresse(HttpExchange ex) {
        return ex.getRemoteAddress().getAddress().getHostAddress();
    }

    private static JsonNode corps(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            byte[] octets = in.readNBytes(MAX_CORPS + 1);
            if (octets.length > MAX_CORPS) {
                throw new RegistryException(413, "Requete trop volumineuse.");
            }
            if (octets.length == 0) {
                return JsonViews.MAPPER.createObjectNode();
            }
            JsonNode n = JsonViews.MAPPER.readTree(octets);
            if (n == null || !n.isObject()) {
                throw new RegistryException(400, "Corps JSON invalide.");
            }
            return n;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new RegistryException(400, "Corps JSON invalide.");
        }
    }

    private static String texte(JsonNode c, String champ) {
        JsonNode v = c.path(champ);
        return v.isTextual() ? v.asText() : "";
    }

    private static double nombre(JsonNode c, String champ) {
        JsonNode v = c.path(champ);
        if (!v.isNumber()) {
            throw new RegistryException(400, "Coordonnees GPS invalides.");
        }
        return v.asDouble();
    }

    private static int entier(String valeur, int defaut, int min, int max) {
        if (valeur == null) {
            return defaut;
        }
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(valeur)));
        } catch (NumberFormatException e) {
            return defaut;
        }
    }

    private static Map<String, String> requeteParametres(HttpExchange ex) {
        Map<String, String> m = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) {
            return m;
        }
        for (String p : q.split("&")) {
            int i = p.indexOf('=');
            if (i > 0) {
                m.put(URLDecoder.decode(p.substring(0, i), StandardCharsets.UTF_8),
                        URLDecoder.decode(p.substring(i + 1), StandardCharsets.UTF_8));
            }
        }
        return m;
    }

    private static ObjectNode ok() {
        ObjectNode n = JsonViews.MAPPER.createObjectNode();
        n.put("ok", true);
        return n;
    }

    static void entetesSecurite(Headers h) {
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        h.set("Referrer-Policy", "same-origin");
    }

    private static void envoyer(HttpExchange ex, int status, JsonNode json) throws IOException {
        byte[] octets = json.toString().getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        entetesSecurite(h);
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, octets.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(octets);
        }
    }

    private static void envoyerErreur(HttpExchange ex, int status, String message) throws IOException {
        ObjectNode n = JsonViews.MAPPER.createObjectNode();
        n.put("erreur", message);
        envoyer(ex, status, n);
    }
}
