package com.drina.web;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sessions de connexion du site web : un jeton aleatoire (256 bits) place dans un cookie HttpOnly,
 * associe cote serveur a l'identifiant du proprietaire. Les sessions vivent en memoire :
 * un redemarrage du serveur deconnecte les utilisateurs.
 */
public class SessionManager {

    public static final long DUREE_MS = 7L * 24 * 3600 * 1000;

    private static final class Session {
        final int ownerId;
        final long expire;

        Session(int ownerId, long expire) {
            this.ownerId = ownerId;
            this.expire = expire;
        }
    }

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public String creer(int ownerId) {
        purger();
        byte[] octets = new byte[32];
        random.nextBytes(octets);
        String jeton = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        sessions.put(jeton, new Session(ownerId, System.currentTimeMillis() + DUREE_MS));
        return jeton;
    }

    /** Identifiant du proprietaire connecte, ou null si le jeton est inconnu ou expire. */
    public Integer ownerId(String jeton) {
        if (jeton == null) {
            return null;
        }
        Session s = sessions.get(jeton);
        if (s == null) {
            return null;
        }
        if (s.expire < System.currentTimeMillis()) {
            sessions.remove(jeton);
            return null;
        }
        return s.ownerId;
    }

    public void detruire(String jeton) {
        if (jeton != null) {
            sessions.remove(jeton);
        }
    }

    private void purger() {
        long maintenant = System.currentTimeMillis();
        sessions.values().removeIf(s -> s.expire < maintenant);
    }
}
