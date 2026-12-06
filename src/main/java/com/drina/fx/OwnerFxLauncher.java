package com.drina.fx;

import javafx.application.Application;

/**
 * Point d'entree de l'ESPACE PROPRIETAIRE JavaFX.
 * Cette classe n'etend pas Application : lancer directement une classe Application depuis
 * l'IDE (sans module-path) provoque "JavaFX runtime components are missing".
 */
public class OwnerFxLauncher {

    public static void main(String[] args) {
        Application.launch(OwnerFxApp.class, args);
    }
}
