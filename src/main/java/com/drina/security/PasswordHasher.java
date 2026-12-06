package com.drina.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;

/**
 * Hachage des mots de passe : PBKDF2 (HMAC-SHA256) avec un sel aleatoire par utilisateur.
 * On ne conserve jamais le mot de passe en clair, seulement (sel, hash).
 */
public final class PasswordHasher {

    private static final int ITERATIONS = 65_536;
    private static final int TAILLE_CLE_BITS = 256;

    private PasswordHasher() { }

    public static byte[] nouveauSel() {
        byte[] sel = new byte[16];
        new SecureRandom().nextBytes(sel);
        return sel;
    }

    public static byte[] hacher(char[] motDePasse, byte[] sel) {
        try {
            PBEKeySpec spec = new PBEKeySpec(motDePasse, sel, ITERATIONS, TAILLE_CLE_BITS);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("Hachage impossible", e);
        }
    }

    /** Comparaison a temps constant (evite de reveler le mot de passe par le temps de reponse). */
    public static boolean verifier(char[] motDePasse, byte[] sel, byte[] hashAttendu) {
        return MessageDigest.isEqual(hacher(motDePasse, sel), hashAttendu);
    }
}
