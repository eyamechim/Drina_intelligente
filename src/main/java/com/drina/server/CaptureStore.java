package com.drina.server;

import com.drina.model.Capture;
import com.drina.model.Espece;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Historique des captures en memoire + statistiques.
 * Listener du recepteur UDP (ecriture) et source de donnees du service RMI (lecture) :
 * deux threads differents y accedent, donc toutes les methodes sont synchronized.
 */
public class CaptureStore implements CaptureListener {

    private static final int CAPACITE_MAX = 10_000; // evite de grossir sans limite

    private final LinkedList<Capture> captures = new LinkedList<>();

    @Override
    public synchronized void onCapture(Capture capture) {
        captures.addLast(capture);
        if (captures.size() > CAPACITE_MAX) {
            captures.removeFirst();
        }
    }

    public synchronized int getTotal() {
        return captures.size();
    }

    public synchronized long getPoidsTotalGrammes() {
        long total = 0;
        for (Capture c : captures) {
            total += c.getPoidsGrammes();
        }
        return total;
    }

    public synchronized Map<Espece, Integer> statsParEspece() {
        Map<Espece, Integer> stats = new EnumMap<>(Espece.class);
        for (Capture c : captures) {
            stats.merge(c.getEspece(), 1, Integer::sum);
        }
        return stats;
    }

    public synchronized Map<Integer, Integer> statsParDrina() {
        Map<Integer, Integer> stats = new TreeMap<>();
        for (Capture c : captures) {
            stats.merge(c.getDrinaId(), 1, Integer::sum);
        }
        return stats;
    }

    /** Les n dernieres captures (de la plus ancienne a la plus recente). */
    public synchronized List<Capture> dernieres(int n) {
        int taille = captures.size();
        int debut = Math.max(0, taille - Math.max(0, n));
        return new ArrayList<>(captures.subList(debut, taille));
    }

    public synchronized int compter(int drinaId) {
        int n = 0;
        for (Capture c : captures) {
            if (c.getDrinaId() == drinaId) {
                n++;
            }
        }
        return n;
    }

    public synchronized long poidsTotal(int drinaId) {
        long total = 0;
        for (Capture c : captures) {
            if (c.getDrinaId() == drinaId) {
                total += c.getPoidsGrammes();
            }
        }
        return total;
    }

    /** Les n dernieres captures d'une drina, de la plus recente a la plus ancienne. */
    public synchronized List<Capture> dernieresDeDrina(int drinaId, int n) {
        List<Capture> resultat = new ArrayList<>();
        Iterator<Capture> it = captures.descendingIterator();
        while (it.hasNext() && resultat.size() < n) {
            Capture c = it.next();
            if (c.getDrinaId() == drinaId) {
                resultat.add(c);
            }
        }
        return resultat;
    }
}
