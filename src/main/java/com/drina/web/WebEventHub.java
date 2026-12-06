package com.drina.web;

import com.drina.model.Capture;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Diffuse en direct les captures vers les navigateurs connectes (Server-Sent Events).
 * Alimente par le pont JMS : chaque capture arrive avec l'identifiant du proprietaire,
 * et n'est transmise qu'aux onglets de CE proprietaire.
 */
public class WebEventHub {

    /** Un onglet connecte : une file de messages JSON deja formates. */
    public static final class Abonnement {
        final int ownerId;
        final BlockingQueue<String> file = new ArrayBlockingQueue<>(200);

        Abonnement(int ownerId) {
            this.ownerId = ownerId;
        }

        public BlockingQueue<String> file() {
            return file;
        }
    }

    private final WebRegistry registre;
    private final Map<Integer, Set<Abonnement>> abonnes = new ConcurrentHashMap<>();

    public WebEventHub(WebRegistry registre) {
        this.registre = registre;
    }

    public Abonnement abonner(int ownerId) {
        Abonnement a = new Abonnement(ownerId);
        abonnes.computeIfAbsent(ownerId, k -> new CopyOnWriteArraySet<>()).add(a);
        return a;
    }

    public void desabonner(Abonnement a) {
        Set<Abonnement> s = abonnes.get(a.ownerId);
        if (s != null) {
            s.remove(a);
        }
    }

    public int nombreAbonnes() {
        int n = 0;
        for (Set<Abonnement> s : abonnes.values()) {
            n += s.size();
        }
        return n;
    }

    /** Appelee par le pont JMS pour chaque capture. */
    public void publier(int ownerId, Capture capture) {
        Set<Abonnement> s = abonnes.get(ownerId);
        if (s == null || s.isEmpty()) {
            return;
        }
        String json = JsonViews.capture(capture, registre.drinaWeb(capture.getDrinaId())).toString();
        diffuser(s, "capture", json);
    }

    /** Pousse une alerte (drina prete, De3ech...) aux onglets ouverts de ce proprietaire. */
    public void publierAlerte(int ownerId, String json) {
        Set<Abonnement> s = abonnes.get(ownerId);
        if (s != null && !s.isEmpty()) {
            diffuser(s, "alerte", json);
        }
    }

    /** Chaque element de la file est un bloc Server-Sent Events complet. */
    private static void diffuser(Set<Abonnement> destinataires, String evenement, String json) {
        String bloc = "event: " + evenement + "\ndata: " + json + "\n\n";
        for (Abonnement a : destinataires) {
            if (!a.file.offer(bloc)) {      // onglet trop lent : on abandonne le plus ancien message
                a.file.poll();
                a.file.offer(bloc);
            }
        }
    }
}
