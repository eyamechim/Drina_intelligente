package com.drina.fx;

import javafx.application.Application;
import javafx.stage.Stage;

/** Application JavaFX du proprietaire : ecran de connexion puis tableau de bord. */
public class OwnerFxApp extends Application {

    @Override
    public void start(Stage stage) {
        LoginView.afficher(stage, getHostServices());
        stage.show();
    }
}
