package com.drina.web;

import com.drina.model.Capture;
import com.drina.model.Espece;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * Sonde simulee integree au serveur : meme principe que le DrinaSimulator d'origine (un poisson "entre",
 * la sonde envoie une Capture en UDP au serveur) avec un delai entre poissons configurable.
 */
public class SondeSimulee implements Runnable {

    private final int drinaId;
    private final InetAddress serveur;
    private final int port;
    private final int delaiMinMs;
    private final int delaiMaxMs;
    private final Random random = new Random();
    private volatile boolean running = true;

    public SondeSimulee(int drinaId, String hoteServeur, int port, int delaiMinMs, int delaiMaxMs) throws IOException {
        this.drinaId = drinaId;
        this.serveur = InetAddress.getByName(hoteServeur);
        this.port = port;
        this.delaiMinMs = delaiMinMs;
        this.delaiMaxMs = Math.max(delaiMaxMs, delaiMinMs + 1);
    }

    @Override
    public void run() {
        try (DatagramSocket socket = new DatagramSocket()) {
            while (running) {
                Thread.sleep(delaiMinMs + random.nextInt(delaiMaxMs - delaiMinMs));
                Capture capture = genererCapture();
                byte[] data = capture.toMessage().getBytes(StandardCharsets.UTF_8);
                socket.send(new DatagramPacket(data, data.length, serveur, port));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            System.err.println("[Sonde simulee " + drinaId + "] erreur reseau : " + e.getMessage());
        }
    }

    private Capture genererCapture() {
        Espece espece = choisirEspece();
        int poids = espece.getPoidsMin() + random.nextInt(espece.getPoidsMax() - espece.getPoidsMin() + 1);
        return new Capture(drinaId, espece, poids, System.currentTimeMillis());
    }

    /** Les especes rares sortent beaucoup moins souvent (~3 %), comme dans le simulateur d'origine. */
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
