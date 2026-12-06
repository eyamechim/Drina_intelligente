package com.drina.server;

import com.drina.model.DrinaInfo;
import com.drina.model.Owner;
import com.drina.security.PasswordHasher;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Registre des proprietaires et de leurs drinas (charge depuis owners.csv et drinas.csv).
 * Lecture seule apres le chargement : peut etre utilise par plusieurs threads sans verrou.
 */
public class OwnerRepository {

    /** Deux drinas plus proches que cette distance sont signalees (risque de confusion/chevauchement). */
    private static final double DISTANCE_MIN_METRES = 100;

    private final Map<String, Owner> parEmail = new HashMap<>();
    private final Map<Integer, Owner> parId = new HashMap<>();
    private final Map<Integer, DrinaInfo> drinas = new TreeMap<>();

    public static OwnerRepository chargerParDefaut() throws IOException {
        OwnerRepository repo = new OwnerRepository();
        repo.chargerProprietaires(lireLignes("/owners.csv"));
        repo.chargerDrinas(lireLignes("/drinas.csv"));
        repo.verifierChevauchements();
        return repo;
    }

    private static List<String> lireLignes(String ressource) throws IOException {
        InputStream in = OwnerRepository.class.getResourceAsStream(ressource);
        if (in == null) {
            throw new FileNotFoundException("Ressource introuvable : " + ressource);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            List<String> lignes = new ArrayList<>();
            String ligne;
            while ((ligne = reader.readLine()) != null) {
                ligne = ligne.trim();
                if (!ligne.isEmpty() && !ligne.startsWith("#")) {
                    lignes.add(ligne);
                }
            }
            return lignes;
        }
    }

    private void chargerProprietaires(List<String> lignes) {
        int id = 1;
        for (String ligne : lignes) {
            String[] p = ligne.split(";");
            if (p.length != 3) {
                throw new IllegalArgumentException("owners.csv : ligne invalide : " + ligne);
            }
            String email = p[0].trim().toLowerCase(Locale.ROOT);
            Owner owner = Owner.creer(id++, p[1].trim(), email, p[2].trim());
            parEmail.put(email, owner);
            parId.put(owner.getId(), owner);
        }
    }

    private void chargerDrinas(List<String> lignes) {
        for (String ligne : lignes) {
            String[] p = ligne.split(";");
            if (p.length != 5) {
                throw new IllegalArgumentException("drinas.csv : ligne invalide : " + ligne);
            }
            Owner owner = parEmail.get(p[1].trim().toLowerCase(Locale.ROOT));
            if (owner == null) {
                throw new IllegalArgumentException("drinas.csv : proprietaire inconnu : " + p[1]);
            }
            int id = Integer.parseInt(p[0].trim());
            if (drinas.containsKey(id)) {
                throw new IllegalArgumentException("drinas.csv : id de drina en double : " + id);
            }
            drinas.put(id, new DrinaInfo(id, owner.getId(), p[2].trim(),
                    Double.parseDouble(p[3].trim()), Double.parseDouble(p[4].trim())));
        }
    }

    private void verifierChevauchements() {
        List<DrinaInfo> liste = new ArrayList<>(drinas.values());
        for (int i = 0; i < liste.size(); i++) {
            for (int j = i + 1; j < liste.size(); j++) {
                DrinaInfo a = liste.get(i);
                DrinaInfo b = liste.get(j);
                double d = distanceMetres(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude());
                if (d < DISTANCE_MIN_METRES) {
                    System.err.println("[Registre] ATTENTION : drinas #" + a.getId() + " et #" + b.getId()
                            + " trop proches (" + Math.round(d) + " m)");
                }
            }
        }
    }

    /** Distance entre deux points GPS (formule de Haversine). */
    static double distanceMetres(double lat1, double lon1, double lat2, double lon2) {
        double rayonTerre = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * rayonTerre * Math.asin(Math.sqrt(a));
    }

    /** Retourne le proprietaire si email + mot de passe sont corrects, sinon null. */
    public Owner authentifier(String email, String motDePasse) {
        Owner owner = parEmail.get(email.trim().toLowerCase(Locale.ROOT));
        if (owner == null) {
            // meme duree de calcul que pour un vrai compte : ne revele pas si l'email existe
            PasswordHasher.hacher(motDePasse.toCharArray(), new byte[16]);
            return null;
        }
        return owner.verifierMotDePasse(motDePasse) ? owner : null;
    }

    public DrinaInfo drina(int drinaId) {
        return drinas.get(drinaId);
    }

    public Owner proprietaireDe(int drinaId) {
        DrinaInfo d = drinas.get(drinaId);
        return d == null ? null : parId.get(d.getOwnerId());
    }

    public List<DrinaInfo> drinasDe(int ownerId) {
        List<DrinaInfo> resultat = new ArrayList<>();
        for (DrinaInfo d : drinas.values()) {
            if (d.getOwnerId() == ownerId) {
                resultat.add(d);
            }
        }
        return resultat;
    }
}
