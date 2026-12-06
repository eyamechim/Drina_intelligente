package com.drina.web;

/** Erreur metier du site (saisie invalide, doublon...) : le message est affiche tel quel a l'utilisateur. */
public class RegistryException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;

    public RegistryException(int status, String message) {
        super(message);
        this.status = status;
    }

    /** Code HTTP suggere (400 saisie invalide, 403 refuse, 404 introuvable, 409 conflit). */
    public int getStatus() {
        return status;
    }
}
