package com.drina.model;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Un poisson entre dans une drina : c'est le message echange entre
 * le simulateur (sonde) et le serveur.
 * Format sur le reseau (UDP) : drinaId;ESPECE;poidsGrammes;timestampMs
 */
public class Capture implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String SEP = ";";

    private final int drinaId;
    private final Espece espece;
    private final int poidsGrammes;
    private final long timestamp;

    public Capture(int drinaId, Espece espece, int poidsGrammes, long timestamp) {
        this.drinaId = drinaId;
        this.espece = espece;
        this.poidsGrammes = poidsGrammes;
        this.timestamp = timestamp;
    }

    public int getDrinaId() { return drinaId; }
    public Espece getEspece() { return espece; }
    public int getPoidsGrammes() { return poidsGrammes; }
    public long getTimestamp() { return timestamp; }

    /** Encode la capture en texte pour l'envoyer dans un paquet UDP. */
    public String toMessage() {
        return drinaId + SEP + espece.name() + SEP + poidsGrammes + SEP + timestamp;
    }

    /** Decode un message recu. Leve IllegalArgumentException si le format est invalide. */
    public static Capture fromMessage(String message) {
        String[] p = message.trim().split(SEP);
        if (p.length != 4) {
            throw new IllegalArgumentException("Message invalide : " + message);
        }
        try {
            return new Capture(
                    Integer.parseInt(p[0]),
                    Espece.valueOf(p[1]),
                    Integer.parseInt(p[2]),
                    Long.parseLong(p[3]));
        } catch (IllegalArgumentException e) { // inclut NumberFormatException
            throw new IllegalArgumentException("Message invalide : " + message, e);
        }
    }

    /** Message lisible pour le proprietaire (sera utilise pour la notification JMS). */
    public String toNotification() {
        String heure = new SimpleDateFormat("HH:mm:ss").format(new Date(timestamp));
        return String.format("[%s] Drina #%d : %s (%d g)%s",
                heure, drinaId, espece.getLabel(), poidsGrammes,
                espece.isRare() ? "  ** ESPECE RARE **" : "");
    }

    @Override
    public String toString() {
        return toNotification();
    }
}
