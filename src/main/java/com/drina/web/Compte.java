package com.drina.web;

import com.drina.model.Owner;
import com.drina.security.PasswordHasher;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Compte utilisateur du site web (nom, email, mot de passe hache avec le PasswordHasher du projet).
 * Il fournit aussi un {@link Owner} : c'est l'objet que comprennent les classes d'origine
 * (CapturePublisher, TcpGateway...), qui ne servent qu'a lire son identifiant.
 */
public final class Compte {

    private final int id;
    private final String nom;
    private final String email;
    private final byte[] sel;
    private final byte[] hash;
    private final long creeLe;
    private final Owner owner;

    private Compte(int id, String nom, String email, byte[] sel, byte[] hash, long creeLe) {
        this.id = id;
        this.nom = nom;
        this.email = email;
        this.sel = sel;
        this.hash = hash;
        this.creeLe = creeLe;
        // l'authentification passe par ce Compte ; l'Owner n'est qu'un porteur d'identite (mot de passe sans valeur)
        this.owner = Owner.creer(id, nom, email, Base64.getEncoder().encodeToString(PasswordHasher.nouveauSel()));
    }

    public static Compte creer(int id, String nom, String email, String motDePasse) {
        byte[] sel = PasswordHasher.nouveauSel();
        return new Compte(id, nom, email, sel, PasswordHasher.hacher(motDePasse.toCharArray(), sel),
                System.currentTimeMillis());
    }

    public static Compte restaurer(int id, String nom, String email, String selBase64, String hashBase64, long creeLe) {
        return new Compte(id, nom, email, Base64.getDecoder().decode(selBase64),
                Base64.getDecoder().decode(hashBase64), creeLe);
    }

    public Compte avecNom(String nouveauNom) {
        return new Compte(id, nouveauNom, email, sel, hash, creeLe);
    }

    public Compte avecMotDePasse(String motDePasse) {
        byte[] nouveauSel = PasswordHasher.nouveauSel();
        return new Compte(id, nom, email, nouveauSel, PasswordHasher.hacher(motDePasse.toCharArray(), nouveauSel), creeLe);
    }

    public boolean verifier(String motDePasse) {
        return PasswordHasher.verifier(motDePasse.toCharArray(), sel, hash);
    }

    public int getId() { return id; }
    public String getNom() { return nom; }
    public String getEmail() { return email; }
    public long getCreeLe() { return creeLe; }
    public Owner owner() { return owner; }
    String selBase64() { return Base64.getEncoder().encodeToString(sel); }
    String hashBase64() { return Base64.getEncoder().encodeToString(hash); }
}
