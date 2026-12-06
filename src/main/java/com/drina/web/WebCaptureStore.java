package com.drina.web;

import com.drina.model.Capture;
import com.drina.model.Espece;
import com.drina.server.CaptureStore;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;

/**
 * Historique du site web : une sous-classe de {@link CaptureStore}. Le CaptureStore d'origine continue de
 * fonctionner a l'identique (service RMI, passerelle TCP) ; cette version y ajoute :
 *  - un historique plus long (200 000 captures) qui survit au redemarrage (data/captures.csv),
 *  - les statistiques detaillees du site (par heure, par jour, par espece, records).
 */
public class WebCaptureStore extends CaptureStore {

    private static final int CAPACITE_MAX = 200_000;

    private final LinkedList<Capture> historique = new LinkedList<>();
    private Path fichier;
    private BufferedWriter ecriture;

    @Override
    public synchronized void onCapture(Capture capture) {
        super.onCapture(capture); // comportement d'origine conserve
        historique.addLast(capture);
        if (historique.size() > CAPACITE_MAX) {
            historique.removeFirst();
        }
        if (ecriture != null) {
            try {
                ecriture.write(capture.toMessage());
                ecriture.newLine();
                ecriture.flush();
            } catch (IOException e) {
                System.err.println("[Historique] ecriture impossible : " + e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ persistance

    /** Recharge l'historique (en ignorant les drinas supprimees) puis y ajoute chaque nouvelle capture. */
    public synchronized void activerPersistance(Path fichier, IntPredicate drinaConnue) throws IOException {
        this.fichier = fichier;
        int lues = 0;
        if (Files.exists(fichier)) {
            try (BufferedReader reader = Files.newBufferedReader(fichier, StandardCharsets.UTF_8)) {
                String ligne;
                while ((ligne = reader.readLine()) != null) {
                    try {
                        Capture c = Capture.fromMessage(ligne);
                        lues++;
                        if (drinaConnue.test(c.getDrinaId())) {
                            super.onCapture(c);        // alimente aussi le store d'origine (RMI)
                            historique.addLast(c);
                            if (historique.size() > CAPACITE_MAX) {
                                historique.removeFirst();
                            }
                        }
                    } catch (IllegalArgumentException e) {
                        // ligne abimee : ignoree
                    }
                }
            }
            if (lues > historique.size()) {
                reecrire(); // compacte le fichier
            }
        }
        ecriture = Files.newBufferedWriter(fichier, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        System.out.println("[Historique] " + historique.size() + " capture(s) rechargee(s) depuis " + fichier);
    }

    private void reecrire() throws IOException {
        Path temporaire = fichier.resolveSibling(fichier.getFileName() + ".tmp");
        try (BufferedWriter w = Files.newBufferedWriter(temporaire, StandardCharsets.UTF_8)) {
            for (Capture c : historique) {
                w.write(c.toMessage());
                w.newLine();
            }
        }
        Files.move(temporaire, fichier, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Efface l'historique web d'une drina supprimee (le CaptureStore d'origine n'a pas cette operation). */
    public synchronized void supprimerHistorique(int drinaId) {
        historique.removeIf(c -> c.getDrinaId() == drinaId);
        if (fichier != null) {
            try {
                if (ecriture != null) {
                    ecriture.close();
                }
                reecrire();
                ecriture = Files.newBufferedWriter(fichier, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                System.err.println("[Historique] nettoyage impossible : " + e.getMessage());
            }
        }
    }

    public synchronized void fermer() {
        if (ecriture != null) {
            try {
                ecriture.close();
            } catch (IOException ignored) {
                // arret
            }
            ecriture = null;
        }
    }

    // ------------------------------------------------------------------ lecture

    public synchronized List<Capture> historiqueDrina(int drinaId, int n) {
        List<Capture> resultat = new ArrayList<>();
        Iterator<Capture> it = historique.descendingIterator();
        while (it.hasNext() && resultat.size() < n) {
            Capture c = it.next();
            if (c.getDrinaId() == drinaId) {
                resultat.add(c);
            }
        }
        return resultat;
    }

    public synchronized List<Capture> historiqueDe(Set<Integer> drinaIds, int n) {
        List<Capture> resultat = new ArrayList<>();
        Iterator<Capture> it = historique.descendingIterator();
        while (it.hasNext() && resultat.size() < n) {
            Capture c = it.next();
            if (drinaIds.contains(c.getDrinaId())) {
                resultat.add(c);
            }
        }
        return resultat;
    }

    /** Remplissage d'une drina depuis 'depuisMs' : { nombre de poissons, poids en grammes, nombre d'especes rares }. */
    public synchronized int[] compterDepuis(int drinaId, long depuisMs) {
        int[] r = new int[3];
        Iterator<Capture> it = historique.descendingIterator();
        while (it.hasNext()) {
            Capture c = it.next();
            if (c.getTimestamp() < depuisMs) {
                break; // l'historique est dans l'ordre d'arrivee : le reste est plus ancien
            }
            if (c.getDrinaId() == drinaId) {
                r[0]++;
                r[1] += c.getPoidsGrammes();
                if (c.getEspece().isRare()) {
                    r[2]++;
                }
            }
        }
        return r;
    }

    // ------------------------------------------------------------------ statistiques detaillees

    public static final class Tranche {
        public final long debut;
        public int nombre;
        public long poidsGrammes;

        Tranche(long debut) {
            this.debut = debut;
        }
    }

    public static final class Resume {
        public int total;
        public long poidsGrammes;
        public int rares;
        public int derniereHeure;
        public int dernieres24h;
        public long derniereCapture;
        public Capture plusGros;
        public int cycleNombre;      // poissons depuis le debut du cycle (derniere recuperation)
        public long cyclePoids;
        public int cycleRares;
        public final Map<Espece, int[]> especes = new EnumMap<>(Espece.class); // [nombre, poids]
        public final List<Tranche> heures = new ArrayList<>(); // 24 tranches d'une heure
        public final List<Tranche> jours = new ArrayList<>();  // 7 tranches d'un jour

        public int poidsMoyenGrammes() {
            return total == 0 ? 0 : (int) (poidsGrammes / total);
        }
    }

    /** Une seule passe sur l'historique pour toutes les statistiques d'un ensemble de drinas. */
    public synchronized Resume resume(Set<Integer> drinaIds, long maintenantMs) {
        return resume(drinaIds, maintenantMs, Long.MAX_VALUE);
    }

    /** Idem, avec en plus le remplissage du cycle en cours : captures dont l'horodatage est >= depuisMs. */
    public synchronized Resume resume(Set<Integer> drinaIds, long maintenantMs, long depuisMs) {
        Resume r = new Resume();
        ZoneId zone = ZoneId.systemDefault();
        ZonedDateTime maintenant = Instant.ofEpochMilli(maintenantMs).atZone(zone);
        long heureCourante = maintenant.truncatedTo(ChronoUnit.HOURS).toInstant().toEpochMilli();
        long jourCourant = maintenant.truncatedTo(ChronoUnit.DAYS).toInstant().toEpochMilli();
        long[] debutsHeures = new long[24];
        for (int i = 0; i < 24; i++) {
            debutsHeures[i] = maintenant.truncatedTo(ChronoUnit.HOURS).minusHours(23 - i).toInstant().toEpochMilli();
            r.heures.add(new Tranche(debutsHeures[i]));
        }
        long[] debutsJours = new long[7];
        for (int i = 0; i < 7; i++) {
            debutsJours[i] = maintenant.truncatedTo(ChronoUnit.DAYS).minusDays(6 - i).toInstant().toEpochMilli();
            r.jours.add(new Tranche(debutsJours[i]));
        }
        for (Capture c : historique) {
            if (!drinaIds.contains(c.getDrinaId())) {
                continue;
            }
            r.total++;
            r.poidsGrammes += c.getPoidsGrammes();
            if (c.getEspece().isRare()) {
                r.rares++;
            }
            if (c.getTimestamp() >= depuisMs) {
                r.cycleNombre++;
                r.cyclePoids += c.getPoidsGrammes();
                if (c.getEspece().isRare()) {
                    r.cycleRares++;
                }
            }
            if (c.getTimestamp() > r.derniereCapture) {
                r.derniereCapture = c.getTimestamp();
            }
            if (r.plusGros == null || c.getPoidsGrammes() > r.plusGros.getPoidsGrammes()) {
                r.plusGros = c;
            }
            int[] e = r.especes.computeIfAbsent(c.getEspece(), k -> new int[2]);
            e[0]++;
            e[1] += c.getPoidsGrammes();
            long t = c.getTimestamp();
            if (t >= maintenantMs - 3_600_000L) {
                r.derniereHeure++;
            }
            if (t >= debutsHeures[0] && t < heureCourante + 3_600_000L) {
                int idx = (int) ((t - debutsHeures[0]) / 3_600_000L);
                if (idx >= 0 && idx < 24) {
                    Tranche h = r.heures.get(idx);
                    h.nombre++;
                    h.poidsGrammes += c.getPoidsGrammes();
                    r.dernieres24h++;
                }
            }
            if (t >= debutsJours[0] && t < jourCourant + 86_400_000L) {
                for (int i = 6; i >= 0; i--) {
                    if (t >= debutsJours[i]) {
                        Tranche j = r.jours.get(i);
                        j.nombre++;
                        j.poidsGrammes += c.getPoidsGrammes();
                        break;
                    }
                }
            }
        }
        return r;
    }
}
