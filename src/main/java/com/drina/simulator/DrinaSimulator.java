package com.drina.simulator;

import com.drina.model.Capture;
import com.drina.model.Espece;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * Simule UNE drina : a intervalles aleatoires, un poisson "entre" et
 * la sonde envoie une Capture au serveur via UDP.
 */
public class DrinaSimulator implements Runnable {

    private static final int DELAI_MIN_MS = 1000;
    private static final int DELAI_MAX_MS = 5000;

    private final int drinaId;
    private final InetAddress serveur;
    private final int port;
    private final Random random = new Random();
    private volatile boolean running = true;

    public DrinaSimulator(int drinaId, String hoteServeur, int port) throws IOException {
        this.drinaId = drinaId;
        this.serveur = InetAddress.getByName(hoteServeur);
        this.port = port;
    }

    @Override
    public void run() {
        try (DatagramSocket socket = new DatagramSocket()) {
            while (running) {
                Thread.sleep(DELAI_MIN_MS + random.nextInt(DELAI_MAX_MS - DELAI_MIN_MS));
                Capture capture = genererCapture();
                byte[] data = capture.toMessage().getBytes(StandardCharsets.UTF_8);
                socket.send(new DatagramPacket(data, data.length, serveur, port));
                System.out.println("[Sonde " + drinaId + "] envoye -> " + capture);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // arret demande
        } catch (IOException e) {
            System.err.println("[Sonde " + drinaId + "] erreur reseau : " + e.getMessage());
        }
    }

    private Capture genererCapture() {
        Espece espece = choisirEspece();
        int poids = espece.getPoidsMin()
                + random.nextInt(espece.getPoidsMax() - espece.getPoidsMin() + 1);
        return new Capture(drinaId, espece, poids, System.currentTimeMillis());
    }

    /** Les especes rares sortent beaucoup moins souvent (~3%). */
    private Espece choisirEspece() {
        Espece[] toutes = Espece.values();
        Espece e;
        do {
            e = toutes[random.nextInt(toutes.length)];
        } while (e.isRare() && random.nextInt(100) >= 3 * toutes.length);
        return e;
    }

    public void stop() {
        running = false;
    }
}
