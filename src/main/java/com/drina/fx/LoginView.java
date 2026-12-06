package com.drina.fx;

import com.drina.client.GatewayClient;
import com.fasterxml.jackson.databind.JsonNode;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** Ecran de connexion : serveur + email + mot de passe. */
final class LoginView {

    private LoginView() { }

    static void afficher(Stage stage, HostServices hostServices) {
        Label titre = new Label("Drina intelligente");
        titre.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");

        TextField champHote = new TextField("localhost");
        TextField champEmail = new TextField();
        champEmail.setPromptText("ali@drina.tn");
        PasswordField champMotDePasse = new PasswordField();

        GridPane grille = new GridPane();
        grille.setHgap(10);
        grille.setVgap(10);
        grille.addRow(0, new Label("Serveur :"), champHote);
        grille.addRow(1, new Label("Email :"), champEmail);
        grille.addRow(2, new Label("Mot de passe :"), champMotDePasse);

        Button bouton = new Button("Se connecter");
        bouton.setDefaultButton(true); // la touche Entree valide
        bouton.setMaxWidth(Double.MAX_VALUE);
        Label message = new Label();

        bouton.setOnAction(e -> seConnecter(stage, hostServices, champHote.getText().trim(),
                champEmail.getText().trim(), champMotDePasse.getText(), bouton, message));

        VBox racine = new VBox(14, titre, grille, bouton, message);
        racine.setPadding(new Insets(24));
        stage.setTitle("Drina intelligente - Connexion");
        stage.setOnCloseRequest(null);
        stage.setScene(new Scene(racine, 380, 290));
    }

    private static void seConnecter(Stage stage, HostServices hostServices, String hote, String email,
                                    String motDePasse, Button bouton, Label message) {
        if (hote.isEmpty() || email.isEmpty() || motDePasse.isEmpty()) {
            message.setText("Remplissez tous les champs.");
            return;
        }
        bouton.setDisable(true);
        message.setText("Connexion...");

        // Les callbacks du client reviennent sur le thread JavaFX grace a Platform::runLater
        GatewayClient client = new GatewayClient(Platform::runLater);
        Task<JsonNode> tache = new Task<JsonNode>() {
            @Override
            protected JsonNode call() throws Exception {
                return client.login(hote, email, motDePasse); // reseau : hors du thread JavaFX
            }
        };
        tache.setOnSucceeded(e -> {
            bouton.setDisable(false);
            JsonNode reponse = tache.getValue();
            if (reponse.path("ok").asBoolean(false)) {
                DashboardView.afficher(stage, hostServices, client, reponse.path("nom").asText(), hote);
            } else {
                message.setText(reponse.path("message").asText("Connexion refusee"));
            }
        });
        tache.setOnFailed(e -> {
            bouton.setDisable(false);
            message.setText("Serveur injoignable (" + tache.getException().getMessage() + ")");
        });
        Thread t = new Thread(tache, "login");
        t.setDaemon(true);
        t.start();
    }
}
