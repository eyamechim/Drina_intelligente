package com.drina.web;

import com.drina.model.Capture;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Moteur d'alertes du site : transforme les donnees recues de la drina en evenements pour son proprietaire.
 *
 * Trois types d'evenements (chacun avec sa propre logique de detection) :
 *  - PRESQUE : la drina approche de son seuil (80 %)   -> declenche par chaque capture (flux JMS)
 *  - PRETE   : le seuil de poissons est atteint        -> declenche par chaque capture (flux JMS)
 *  - DE3ECH  : un De3ech (poisson predateur qui mange les autres) est dans la drina -> signale par la sonde (UDP),
 *              puis rappel urgent chaque minute jusqu'a ce que le pecheur l'ait retire (DE3ECH_RETIRE)
 *  - MSIBA   : la drina a ete deplacee / volee (position GPS a plus de 50 m de sa place) -> position GPS (UDP)
 *  - RECUPEREE : le proprietaire a recupere sa drina (le compteur repart de zero)
 *
 * Chaque alerte est datee, enregistree dans data/alertes.jsonl puis poussee en direct au navigateur (SSE).
 */
public class AlerteService {

    public static final String PRESQUE = "PRESQUE";
    public static final String PRETE = "PRETE";
    public static final String DE3ECH = "DE3ECH";
    public static final String RECUPEREE = "RECUPEREE";
    public static final String DE3ECH_RETIRE = "DE3ECH_RETIRE";
    public static final String MSIBA = "MSIBA";
    public static final String MSIBA_FIN = "MSIBA_FIN";

    /** Msiba : au-dela de cet ecart par rapport a la position enregistree, la drina est consideree comme deplacee / volee. */
    public static final double RAYON_MSIBA_METRES = 50;
    /** Tant que la drina reste deplacee, l'alerte Msiba est renvoyee toutes les 2 minutes (pas de spam). */
    private static final long DELAI_ENTRE_MSIBA_MS = 120_000;

    /** Tant que le De3ech est dans la drina, un rappel urgent est renvoye a ce rythme (toutes les 60 s)... */
    private static final long DELAI_RAPPEL_MS = 60_000;
    /** ...au plus 10 fois. */
    private static final int RAPPELS_MAX = 10;
    private static final int HISTORIQUE_MAX = 500;

    /** Derniere position GPS recue d'une drina (la sonde GPS est distincte de la detection de poissons). */
    public static final class Position {
        public final double latitude;
        public final double longitude;
        public final long timestamp;
        public final double ecartMetres;

        Position(double latitude, double longitude, long timestamp, double ecartMetres) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.timestamp = timestamp;
            this.ecartMetres = ecartMetres;
        }

        public boolean deplacee() {
            return ecartMetres > RAYON_MSIBA_METRES;
        }
    }

    /** Un De3ech (poisson predateur) present dans une drina : il mange les autres poissons tant qu'il y reste. */
    public static final class De3echPresent {
        public final long depuis;
        public final int poidsGrammes;
        volatile long dernierRappel;
        volatile int rappels;

        De3echPresent(long depuis, int poidsGrammes) {
            this.depuis = depuis;
            this.poidsGrammes = poidsGrammes;
            this.dernierRappel = depuis;
        }

        public int getRappels() {
            return rappels;
        }
    }

    private final WebRegistry registre;
    private final WebCaptureStore store;
    private final WebEventHub hub;
    private final SimulatorManager sondes;
    private final Path journal;
    private BufferedWriter ecriture;

    private final Deque<ObjectNode> historique = new ArrayDeque<>();            // la plus recente en premier
    private final Set<Integer> prevenues = ConcurrentHashMap.newKeySet();       // "presque pleine" deja signalee
    private final Map<Integer, Position> positions = new ConcurrentHashMap<>();
    private final Map<Integer, Long> dernierMsiba = new ConcurrentHashMap<>();
    private final Map<Integer, De3echPresent> de3ech = new ConcurrentHashMap<>();
    private final java.util.concurrent.ScheduledExecutorService rappels =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "rappels-de3ech");
                t.setDaemon(true);
                return t;
            });

    public AlerteService(WebRegistry registre, WebCaptureStore store, WebEventHub hub, SimulatorManager sondes,
                         Path journal) throws IOException {
        this.registre = registre;
        this.store = store;
        this.hub = hub;
        this.sondes = sondes;
        this.journal = journal;
        charger();
        rappels.scheduleAtFixedRate(this::rappeler, 5, 5, java.util.concurrent.TimeUnit.SECONDS);
    }

    // ------------------------------------------------------------------ detection

    /** Appelee pour chaque capture recue (via le pont JMS) : la drina est-elle presque pleine, ou prete ? */
    public synchronized void traiter(int ownerId, Capture capture) {
        DrinaWeb d = registre.drinaWeb(capture.getDrinaId());
        if (d == null || d.getOwnerId() != ownerId) {
            return;
        }
        evaluer(d);
    }

    /** Reevalue le remplissage d'une drina (apres une capture ou un changement de seuil). */
    public synchronized void evaluer(int drinaId) {
        DrinaWeb d = registre.drinaWeb(drinaId);
        if (d != null) {
            evaluer(d);
        }
    }

    private void evaluer(DrinaWeb d) {
        if (d.isPrete()) {
            return; // deja signalee : on attend que le proprietaire la recupere
        }
        int[] cycle = store.compterDepuis(d.getId(), d.getRecuperationLe());
        int n = cycle[0];
        if (n >= d.getSeuil()) {
            registre.marquerAlerte(d.getId(), System.currentTimeMillis());
            prevenues.remove(d.getId());
            emettre(PRETE, d, MessagesTunisien.pret(d.getNom(), n, cycle[1], cycle[2]),
                    "Seuil de " + d.getSeuil() + " poissons atteint.", n, cycle[1]);
            sondes.ralentir(d.getId()); // fin du mode rapide du scenario
        } else if (d.getSeuil() >= 5 && n >= (int) Math.ceil(d.getSeuil() * 0.8) && prevenues.add(d.getId())) {
            emettre(PRESQUE, d, MessagesTunisien.presque(d.getNom(), n, cycle[1], d.getSeuil()),
                    n + "/" + d.getSeuil() + " poissons.", n, cycle[1]);
        }
    }

    /**
     * Appelee quand la sonde detecte un De3ech (poisson predateur) dans la drina (UDP : idDrina;DE3ECH;poids;ts).
     * Le De3ech mange les autres poissons tant qu'il reste : le proprietaire doit venir le retirer au plus vite.
     * Premiere detection -> alerte DE3ECH immediate ; ensuite un rappel urgent par minute tant qu'il n'est pas retire.
     */
    public synchronized void traiterDe3ech(int drinaId, int poidsGrammes, long timestamp) {
        DrinaWeb d = registre.drinaWeb(drinaId);
        if (d == null || de3ech.containsKey(drinaId)) {
            return; // inconnue, ou De3ech deja signale (les rappels suivent leur cours)
        }
        long maintenant = System.currentTimeMillis();
        de3ech.put(drinaId, new De3echPresent(maintenant, poidsGrammes));
        int[] cycle = store.compterDepuis(drinaId, d.getRecuperationLe());
        emettre(DE3ECH, d, MessagesTunisien.DE3ECH, detailDe3ech(d, poidsGrammes, cycle[0], cycle[1], 0), cycle[0], cycle[1]);
    }

    /**
     * MSIBA - appelee pour chaque position GPS de la sonde (UDP : idDrina;POS;lat;lon;ts).
     * Si la drina est a plus de 50 m de sa position enregistree, quelqu'un l'a deplacee ou volee :
     * alerte immediate puis rappel toutes les 2 minutes ; quand elle revient en place, un message de fin est envoye.
     * Cette detection est totalement independante de celle des poissons (drina pleine) et du De3ech.
     */
    public synchronized void traiterPosition(int drinaId, double lat, double lon, long timestamp) {
        DrinaWeb d = registre.drinaWeb(drinaId);
        if (d == null) {
            return;
        }
        double ecart = WebRegistry.distanceMetres(d.getLatitude(), d.getLongitude(), lat, lon);
        positions.put(drinaId, new Position(lat, lon, timestamp, ecart));
        if (ecart <= RAYON_MSIBA_METRES) {
            if (dernierMsiba.remove(drinaId) != null) {
                emettre(MSIBA_FIN, d, "Alhamdulillah ! «" + d.getNom() + "» est revenue a sa place. 🙏",
                        "La drina est de nouveau a moins de " + Math.round(RAYON_MSIBA_METRES) + " m de sa position.", 0, 0);
            }
            return;
        }
        long maintenant = System.currentTimeMillis();
        Long precedent = dernierMsiba.get(drinaId);
        if (precedent == null || maintenant - precedent >= DELAI_ENTRE_MSIBA_MS) {
            dernierMsiba.put(drinaId, maintenant);
            int[] cycle = store.compterDepuis(drinaId, d.getRecuperationLe());
            emettre(MSIBA, d, MessagesTunisien.msiba(Math.round(ecart)),
                    "«" + d.getNom() + "» a quitte sa position : " + Math.round(ecart) + " m d'ecart (limite : "
                            + Math.round(RAYON_MSIBA_METRES) + " m). Deplacement anormal ou vol probable"
                            + (cycle[0] > 0 ? " — " + cycle[0] + " poisson(s) a bord." : "."), cycle[0], cycle[1]);
        }
    }

    public Position position(int drinaId) {
        return positions.get(drinaId);
    }

    private static String detailDe3ech(DrinaWeb d, int poidsG, int poissons, long poidsPoissons, int rappel) {
        String danger = poissons > 0
                ? poissons + " poisson(s) (" + poids(poidsPoissons) + ") en danger dans «" + d.getNom() + "»."
                : "«" + d.getNom() + "» est encore vide, mais il ne faut pas le laisser s'installer.";
        return (rappel > 0 ? "RAPPEL " + rappel + " — " : "") + "Un De3ech (" + poids(poidsG) + "), poisson predateur, est dans la drina. "
                + danger + " Viens vite le retirer !";
    }

    private static String poids(long g) {
        return g >= 1000 ? String.format(java.util.Locale.FRANCE, "%.2f kg", g / 1000.0) : g + " g";
    }

    /** Toutes les 5 s : rappel urgent pour chaque drina ou le De3ech est toujours la. */
    private synchronized void rappeler() {
        long maintenant = System.currentTimeMillis();
        for (Map.Entry<Integer, De3echPresent> e : de3ech.entrySet()) {
            De3echPresent p = e.getValue();
            DrinaWeb d = registre.drinaWeb(e.getKey());
            if (d == null) {
                de3ech.remove(e.getKey());
                continue;
            }
            if (p.rappels < RAPPELS_MAX && maintenant - p.dernierRappel >= DELAI_RAPPEL_MS) {
                p.dernierRappel = maintenant;
                p.rappels++;
                int[] cycle = store.compterDepuis(d.getId(), d.getRecuperationLe());
                emettre(DE3ECH, d, MessagesTunisien.DE3ECH, detailDe3ech(d, p.poidsGrammes, cycle[0], cycle[1], p.rappels),
                        cycle[0], cycle[1]);
            }
        }
    }

    /** Le pecheur a retire le De3ech : fin du danger, rappels arretes. */
    public synchronized ObjectNode retirerDe3ech(DrinaWeb d) {
        De3echPresent p = de3ech.remove(d.getId());
        if (p == null) {
            throw new RegistryException(409, "Aucun De3ech n'est signale dans cette drina.");
        }
        int[] cycle = store.compterDepuis(d.getId(), d.getRecuperationLe());
        return emettre(DE3ECH_RETIRE, d, MessagesTunisien.de3echRetire(d.getNom(), cycle[0]),
                "De3ech retire apres " + Math.max(1, (System.currentTimeMillis() - p.depuis) / 1000) + " s. " + cycle[0]
                        + " poisson(s) sauve(s).", cycle[0], cycle[1]);
    }

    public De3echPresent de3echDe(int drinaId) {
        return de3ech.get(drinaId);
    }

    /** Le proprietaire a recupere sa drina : on enregistre le bilan et le compteur repart de zero. */
    public synchronized ObjectNode recuperer(DrinaWeb d) {
        int[] cycle = store.compterDepuis(d.getId(), d.getRecuperationLe());
        registre.recuperer(d.getId(), System.currentTimeMillis());
        prevenues.remove(d.getId());
        sondes.ralentir(d.getId());
        DrinaWeb apres = registre.drinaWeb(d.getId());
        return emettre(RECUPEREE, apres, MessagesTunisien.recuperee(d.getNom(), cycle[0], cycle[1]),
                cycle[0] + " poissons recuperes.", cycle[0], cycle[1]);
    }

    /** Une drina supprimee n'a plus d'alertes ni de position. */
    public synchronized void oublier(int drinaId) {
        prevenues.remove(drinaId);
        de3ech.remove(drinaId);
        positions.remove(drinaId);
        dernierMsiba.remove(drinaId);
    }

    // ------------------------------------------------------------------ emission + journal

    private ObjectNode emettre(String type, DrinaWeb d, String message, String detail, int captures, long poidsG) {
        long maintenant = System.currentTimeMillis();
        ObjectNode a = JsonViews.MAPPER.createObjectNode();
        a.put("id", maintenant + "-" + d.getId() + "-" + type);
        a.put("type", type);
        a.put("ownerId", d.getOwnerId());
        a.put("drinaId", d.getId());
        a.put("drinaNom", d.getNom());
        a.put("couleur", d.getCouleur());
        a.put("message", message);
        a.put("detail", detail);
        a.put("captures", captures);
        a.put("poidsGrammes", poidsG);
        a.put("seuil", d.getSeuil());
        a.put("timestamp", maintenant);
        historique.addFirst(a);
        while (historique.size() > HISTORIQUE_MAX) {
            historique.removeLast();
        }
        ecrire(a);
        hub.publierAlerte(d.getOwnerId(), a.toString());
        System.out.println("[Alerte " + type + "] drina #" + d.getId() + " : " + message);
        return a;
    }

    /** Dernieres alertes d'un proprietaire (la plus recente d'abord), pour les drinas qui existent encore. */
    public synchronized ArrayNode dernieres(int ownerId, int max) {
        ArrayNode r = JsonViews.MAPPER.createArrayNode();
        for (ObjectNode a : historique) {
            if (a.path("ownerId").asInt() == ownerId && registre.drinaWeb(a.path("drinaId").asInt()) != null) {
                r.add(a);
                if (r.size() >= max) {
                    break;
                }
            }
        }
        return r;
    }

    private void charger() throws IOException {
        if (Files.exists(journal)) {
            try (BufferedReader reader = Files.newBufferedReader(journal, StandardCharsets.UTF_8)) {
                String ligne;
                while ((ligne = reader.readLine()) != null) {
                    try {
                        JsonNode n = JsonViews.MAPPER.readTree(ligne);
                        if (n.isObject()) {
                            historique.addFirst((ObjectNode) n);
                            while (historique.size() > HISTORIQUE_MAX) {
                                historique.removeLast();
                            }
                        }
                    } catch (IOException e) {
                        // ligne abimee : ignoree
                    }
                }
            }
        }
        ecriture = Files.newBufferedWriter(journal, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        System.out.println("[Alertes] " + historique.size() + " alerte(s) rechargee(s) depuis " + journal);
    }

    private void ecrire(ObjectNode a) {
        try {
            ecriture.write(a.toString());
            ecriture.newLine();
            ecriture.flush();
        } catch (IOException e) {
            System.err.println("[Alertes] journal inaccessible : " + e.getMessage());
        }
    }

    public synchronized void fermer() {
        try {
            rappels.shutdownNow();
            if (ecriture != null) {
                ecriture.close();
            }
        } catch (IOException ignored) {
            // arret
        }
    }
}
