package com.drina.web;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Limite le nombre d'evenements (echecs de connexion, inscriptions...) par cle sur une fenetre de temps glissante. */
public class RateLimiter {

    private final Map<String, Deque<Long>> evenements = new ConcurrentHashMap<>();

    /** true si la cle a deja atteint 'max' evenements dans la fenetre. */
    public boolean atteint(String cle, int max, long fenetreMs) {
        Deque<Long> d = evenements.get(cle);
        if (d == null) {
            return false;
        }
        synchronized (d) {
            nettoyer(d, fenetreMs);
            return d.size() >= max;
        }
    }

    public void enregistrer(String cle, long fenetreMs) {
        Deque<Long> d = evenements.computeIfAbsent(cle, k -> new ArrayDeque<>());
        synchronized (d) {
            nettoyer(d, fenetreMs);
            d.addLast(System.currentTimeMillis());
        }
        if (evenements.size() > 10_000) { // garde-fou memoire
            evenements.clear();
        }
    }

    public void oublier(String cle) {
        evenements.remove(cle);
    }

    private static void nettoyer(Deque<Long> d, long fenetreMs) {
        long limite = System.currentTimeMillis() - fenetreMs;
        while (!d.isEmpty() && d.peekFirst() < limite) {
            d.removeFirst();
        }
    }
}
