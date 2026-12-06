package com.drina.web;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;

/**
 * Recepteur UDP des evenements de la sonde autres que les poissons (port 9877) :
 *
 *     idDrina;POS;latitude;longitude;timestampMs        position GPS de la sonde
 *
 * Il est a cote du UdpReceiver d'origine (port 9876, captures de poissons), qui reste inchange.
 * Chaque detection est transmise au service d'alertes, qui previent le proprietaire.
 */
public class EvenementReceiver implements Runnable {

    public static final int PORT_PAR_DEFAUT = 9877;

    private final int port;
    private final AlerteService alertes;
    private final WebRegistry registre;
    private volatile boolean running = true;
    private DatagramSocket socket;

    public EvenementReceiver(int port, WebRegistry registre, AlerteService alertes) {
        this.port = port;
        this.registre = registre;
        this.alertes = alertes;
    }

    @Override
    public void run() {
        try (DatagramSocket s = new DatagramSocket(port)) {
            socket = s;
            System.out.println("[Evenements] ecoute des detections de predateurs De3ech sur le port UDP " + port);
            byte[] tampon = new byte[512];
            while (running) {
                DatagramPacket paquet = new DatagramPacket(tampon, tampon.length);
                s.receive(paquet);
                traiter(new String(paquet.getData(), 0, paquet.getLength(), StandardCharsets.UTF_8).trim());
            }
        } catch (SocketException e) {
            if (running) {
                System.err.println("[Evenements] erreur : " + e.getMessage());
            }
        } catch (Exception e) {
            System.err.println("[Evenements] erreur : " + e.getMessage());
        }
    }

    private void traiter(String message) {
        String[] p = message.split(";");
        boolean de3ech = p.length == 4 && p[1].equals("DE3ECH");
        boolean pos = p.length == 5 && p[1].equals("POS");
        if (!de3ech && !pos) {
            System.err.println("[Evenements] message ignore : " + message);
            return;
        }
        try {
            int drinaId = Integer.parseInt(p[0]);
            if (registre.drinaWeb(drinaId) == null) {
                return; // drina inconnue
            }
            if (de3ech) {
                alertes.traiterDe3ech(drinaId, Integer.parseInt(p[2]), Long.parseLong(p[3]));
            } else {
                alertes.traiterPosition(drinaId, Double.parseDouble(p[2]), Double.parseDouble(p[3]), Long.parseLong(p[4]));
            }
        } catch (NumberFormatException e) {
            System.err.println("[Evenements] message invalide : " + message);
        }
    }

    public void stop() {
        running = false;
        if (socket != null) {
            socket.close();
        }
    }
}
