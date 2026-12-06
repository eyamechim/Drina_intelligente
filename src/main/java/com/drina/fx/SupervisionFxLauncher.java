package com.drina.fx;

import javafx.application.Application;

/**
 * Point d'entree de la SUPERVISION GLOBALE JavaFX (JMS + RMI).
 * Argument optionnel : adresse du serveur pour RMI (par defaut localhost).
 */
public class SupervisionFxLauncher {

    public static void main(String[] args) {
        Application.launch(SupervisionFxApp.class, args);
    }
}
