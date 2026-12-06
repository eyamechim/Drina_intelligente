package com.drina.server;

import com.drina.model.Capture;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Ecoute les sondes des drinas sur un port UDP et notifie les listeners. */
public class UdpReceiver implements Runnable {

    private final int port;
    private final List<CaptureListener> listeners = new CopyOnWriteArrayList<>();
    private volatile boolean running = true;
    private DatagramSocket socket;

    public UdpReceiver(int port) {
        this.port = port;
    }

    public void addListener(CaptureListener listener) {
        listeners.add(listener);
    }

    @Override
    public void run() {
        try {
            socket = new DatagramSocket(port);
            System.out.println("[Serveur] en ecoute UDP sur le port " + port);
            byte[] buffer = new byte[512];
            while (running) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String message = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                try {
                    Capture capture = Capture.fromMessage(message);
                    for (CaptureListener l : listeners) {
                        l.onCapture(capture);
                    }
                } catch (IllegalArgumentException e) {
                    // UDP : n'importe qui peut envoyer n'importe quoi -> on ignore les paquets invalides
                    System.err.println("[Serveur] paquet ignore : " + e.getMessage());
                }
            }
        } catch (SocketException e) {
            if (running) {
                System.err.println("[Serveur] erreur socket : " + e.getMessage());
            } // sinon : fermeture volontaire via stop()
        } catch (IOException e) {
            System.err.println("[Serveur] erreur reseau : " + e.getMessage());
        }
    }

    public void stop() {
        running = false;
        if (socket != null) {
            socket.close(); // debloque receive()
        }
    }
}
