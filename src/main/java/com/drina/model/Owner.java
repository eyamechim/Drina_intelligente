package com.drina.model;

import com.drina.security.PasswordHasher;

/** Un proprietaire de drinas (pecheur) avec son compte. */
public class Owner {

    private final int id;
    private final String nom;
    private final String email;
    private final byte[] sel;
    private final byte[] hash;

    private Owner(int id, String nom, String email, byte[] sel, byte[] hash) {
        this.id = id;
        this.nom = nom;
        this.email = email;
        this.sel = sel;
        this.hash = hash;
    }

    public static Owner creer(int id, String nom, String email, String motDePasse) {
        byte[] sel = PasswordHasher.nouveauSel();
        return new Owner(id, nom, email, sel, PasswordHasher.hacher(motDePasse.toCharArray(), sel));
    }

    public boolean verifierMotDePasse(String motDePasse) {
        return PasswordHasher.verifier(motDePasse.toCharArray(), sel, hash);
    }

    public int getId() { return id; }
    public String getNom() { return nom; }
    public String getEmail() { return email; }
}
