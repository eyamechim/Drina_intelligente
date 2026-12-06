package com.drina.web;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Gere les sondes simulees integrees au serveur : une sonde = un thread qui envoie ses captures en UDP
 * au serveur (exactement comme SimulatorMain ou une vraie sonde). Le site s'en sert pour activer / couper
 * la sonde d'une drina.
 */
public class SimulatorManager implements AutoCloseable {

    private static final int DELAI_MIN_MS = 2000;
    private static final int DELAI_MAX_MS = 9000;
    /** Mode "scenario" : un poisson toutes les 0,5 a 1,5 s, pour voir la drina se remplir en quelques secondes. */
    private static final int RAPIDE_MIN_MS = 500;
    private static final int RAPIDE_MAX_MS = 1500;
    private static final long RAPIDE_DUREE_MAX_S = 180;

    private final ScheduledExecutorService minuteur = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "sonde-minuteur");
        t.setDaemon(true);
        return t;
    });

    /** La sonde "regarde" toutes les 6 s s'il y a un predateur ; un De3ech entre spontanement environ toutes les 30 min. */
    private static final long GUET_PERIODE_S = 6;
    private static final int DE3ECH_UN_SUR = 300;
    /** Position GPS envoyee a chaque coup d'oeil ; un vol (Msiba) arrive environ une fois par heure. */
    private static final int MSIBA_UN_SUR = 600;
    private static final double DECALAGE_MSIBA_DEGRES = 0.002; // ~220 m vers le nord

    private final String hote;
    private final int portUdp;
    private final WebRegistry registre;
    private final int portEvenements;
    private final Random random = new Random();
    private DatagramSocket socketGps;
    private final Map<Integer, Sonde> sondes = new ConcurrentHashMap<>();
    private final Map<Integer, Integer> deplacements = new ConcurrentHashMap<>();   // battements restant deplacee
    private final Map<Integer, ScheduledFuture<?>> gps = new ConcurrentHashMap<>();

    private static final class Sonde {
        final SondeSimulee simulateur;
        final Thread thread;
        final boolean rapide;

        Sonde(SondeSimulee simulateur, Thread thread, boolean rapide) {
            this.simulateur = simulateur;
            this.thread = thread;
            this.rapide = rapide;
        }
    }

    public SimulatorManager(String hote, int portUdp, WebRegistry registre, int portEvenements) {
        this.hote = hote;
        this.portUdp = portUdp;
        this.registre = registre;
        this.portEvenements = portEvenements;
        try {
            this.socketGps = new DatagramSocket();
        } catch (IOException e) {
            System.err.println("[Sondes] socket GPS indisponible : " + e.getMessage());
        }
    }

    /** La sonde signale un predateur De3ech au serveur : idDrina;DE3ECH;poidsGrammes;timestamp (UDP, port des evenements). */
    private void envoyerDe3ech(int drinaId, int poidsG) {
        if (socketGps == null) {
            return;
        }
        try {
            byte[] data = (drinaId + ";DE3ECH;" + poidsG + ";" + System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8);
            socketGps.send(new DatagramPacket(data, data.length, InetAddress.getByName(hote), portEvenements));
        } catch (IOException e) {
            System.err.println("[Sondes] envoi De3ech impossible : " + e.getMessage());
        }
    }

    /** Position GPS de la sonde : idDrina;POS;lat;lon;timestamp (UDP, port des evenements). */
    private void envoyerPosition(int drinaId, double lat, double lon) {
        if (socketGps == null) {
            return;
        }
        try {
            byte[] data = (drinaId + ";POS;" + lat + ";" + lon + ";" + System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8);
            socketGps.send(new DatagramPacket(data, data.length, InetAddress.getByName(hote), portEvenements));
        } catch (IOException e) {
            System.err.println("[Sondes] envoi GPS impossible : " + e.getMessage());
        }
    }

    /**
     * Un coup d'oeil de la sonde (toutes les 6 s) : elle envoie sa position GPS (a quelques metres pres de la place
     * enregistree, ou decalee si quelqu'un a pris la drina), et de temps en temps un De3ech se glisse dans la drina.
     */
    private void guet(int drinaId) {
        DrinaWeb d = registre.drinaWeb(drinaId);
        if (d == null) {
            return;
        }
        if (random.nextInt(DE3ECH_UN_SUR) == 0) {
            envoyerDe3ech(drinaId, 600 + random.nextInt(2400));
        }
        int reste = deplacements.getOrDefault(drinaId, 0);
        if (reste == 0 && random.nextInt(MSIBA_UN_SUR) == 0) {
            reste = 3;
        }
        double lat = d.getLatitude() + (random.nextDouble() - 0.5) * 0.00006;
        double lon = d.getLongitude() + (random.nextDouble() - 0.5) * 0.00006;
        if (reste > 0) {
            lat += DECALAGE_MSIBA_DEGRES;
            deplacements.put(drinaId, reste - 1);
        } else {
            deplacements.remove(drinaId);
        }
        envoyerPosition(drinaId, lat, lon);
    }

    /**
     * Scenario de demonstration "Msiba" : quelqu'un deplace la drina - la sonde envoie 3 positions decalees d'environ
     * 220 m, puis revient a la normale 8 s plus tard. Passe par le vrai circuit UDP -> serveur -> alerte.
     */
    public void simulerMsiba(int drinaId) {
        DrinaWeb d = registre.drinaWeb(drinaId);
        if (d == null) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            minuteur.schedule(() -> envoyerPosition(drinaId, d.getLatitude() + DECALAGE_MSIBA_DEGRES, d.getLongitude()),
                    i, TimeUnit.SECONDS);
        }
        minuteur.schedule(() -> envoyerPosition(drinaId, d.getLatitude(), d.getLongitude()), 8, TimeUnit.SECONDS);
    }

    /**
     * Scenario de demonstration "De3ech" : la sonde detecte un poisson predateur qui vient d'entrer dans la drina.
     * Passe par le vrai circuit UDP -> serveur -> alerte.
     */
    public void simulerDe3ech(int drinaId) {
        if (registre.drinaWeb(drinaId) != null) {
            envoyerDe3ech(drinaId, 1200 + random.nextInt(1800));
        }
    }

    public void demarrerSondesActivees(WebRegistry registre) {
        for (DrinaWeb d : registre.toutesLesDrinasWeb()) {
            synchroniser(d);
        }
        System.out.println("[Sondes] " + sondes.size() + " sonde(s) simulee(s) demarree(s)");
    }

    /** Aligne l'etat de la sonde sur le champ "simulee" de la drina. */
    public synchronized void synchroniser(DrinaWeb drina) {
        if (drina.isSimulee()) {
            demarrer(drina.getId());
        } else {
            arreter(drina.getId());
        }
    }

    private void demarrer(int drinaId) {
        if (sondes.containsKey(drinaId)) {
            return;
        }
        demarrer(drinaId, false);
    }

    private void demarrer(int drinaId, boolean rapide) {
        try {
            SondeSimulee s = rapide
                    ? new SondeSimulee(drinaId, hote, portUdp, RAPIDE_MIN_MS, RAPIDE_MAX_MS)
                    : new SondeSimulee(drinaId, hote, portUdp, DELAI_MIN_MS, DELAI_MAX_MS);
            Thread thread = new Thread(s, "sonde-simulee-" + drinaId);
            thread.setDaemon(true);
            sondes.put(drinaId, new Sonde(s, thread, rapide));
            thread.start();
            gps.computeIfAbsent(drinaId, id -> minuteur.scheduleAtFixedRate(() -> guet(id), 5, GUET_PERIODE_S, TimeUnit.SECONDS));
        } catch (IOException e) {
            System.err.println("[Sondes] impossible de demarrer la sonde #" + drinaId + " : " + e.getMessage());
        }
    }

    /** Scenario de demonstration : la sonde passe en mode rapide (et redevient normale apres 3 min au plus). */
    public synchronized void accelerer(int drinaId) {
        arreter(drinaId);
        demarrer(drinaId, true);
        minuteur.schedule(() -> ralentir(drinaId), RAPIDE_DUREE_MAX_S, TimeUnit.SECONDS);
    }

    /** Remet la sonde a son rythme normal (sans effet si elle n'est pas en mode rapide ou arretee). */
    public synchronized void ralentir(int drinaId) {
        Sonde s = sondes.get(drinaId);
        if (s != null && s.rapide) {
            arreter(drinaId);
            demarrer(drinaId, false);
        }
    }

    public boolean estRapide(int drinaId) {
        Sonde s = sondes.get(drinaId);
        return s != null && s.rapide;
    }

    public synchronized void arreter(int drinaId) {
        Sonde s = sondes.remove(drinaId);
        if (s != null) {
            s.simulateur.stop();
            s.thread.interrupt();
        }
        ScheduledFuture<?> g = gps.remove(drinaId);
        if (g != null) {
            g.cancel(false);
        }
    }

    public boolean estActive(int drinaId) {
        return sondes.containsKey(drinaId);
    }

    @Override
    public synchronized void close() {
        for (Integer id : sondes.keySet().toArray(new Integer[0])) {
            arreter(id);
        }
        minuteur.shutdownNow();
        if (socketGps != null) {
            socketGps.close();
        }
    }
}
