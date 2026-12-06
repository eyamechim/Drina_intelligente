package com.drina.fx;

import com.drina.client.GatewayClient;
import com.fasterxml.jackson.databind.JsonNode;
import javafx.application.HostServices;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.Locale;
import java.util.function.Function;

/**
 * Espace du proprietaire connecte : SES drinas (poissons, poids, GPS), l'historique de la drina
 * selectionnee et les notifications en direct. Donnees fournies par la passerelle TCP.
 *
 * Regle JavaFX : l'interface ne se modifie que sur le thread JavaFX (Application Thread).
 * GatewayClient appelle onMessage/onDisconnected via Platform::runLater, donc c'est deja le cas.
 */
final class DashboardView implements GatewayClient.Listener {

    private static final int MAX_NOTIFICATIONS = 200;

    private final Stage stage;
    private final HostServices hostServices;
    private final GatewayClient client;

    private final ObservableList<DrinaRow> lignes = FXCollections.observableArrayList();
    private final ObservableList<String> notifications = FXCollections.observableArrayList();
    private final ObservableList<String> historique = FXCollections.observableArrayList();
    private final TableView<DrinaRow> table = new TableView<>(lignes);
    private final Label titreHistorique = new Label("Historique (selectionnez une drina)");

    private int drinaSelectionnee = -1;
    private boolean miseAJourEnCours = false; // evite de reagir a la selection restauree par le code

    private DashboardView(Stage stage, HostServices hostServices, GatewayClient client) {
        this.stage = stage;
        this.hostServices = hostServices;
        this.client = client;
    }

    static void afficher(Stage stage, HostServices hostServices, GatewayClient client,
                         String nomProprietaire, String hote) {
        new DashboardView(stage, hostServices, client).construire(nomProprietaire, hote);
    }

    private void construire(String nomProprietaire, String hote) {
        // --- barre du haut
        Label proprietaire = new Label("Proprietaire : " + nomProprietaire);
        proprietaire.setStyle("-fx-font-weight: bold;");
        Button boutonCarte = new Button("Ouvrir la drina sur la carte");
        boutonCarte.setOnAction(e -> ouvrirCarte());
        Button boutonDeconnexion = new Button("Se deconnecter");
        boutonDeconnexion.setOnAction(e -> retourConnexion());
        HBox haut = new HBox(12, proprietaire, boutonCarte, boutonDeconnexion);
        haut.setAlignment(Pos.CENTER_LEFT);
        haut.setPadding(new Insets(10));

        // --- tableau des drinas
        table.getColumns().add(colonne("Drina", r -> r.nom));
        table.getColumns().add(colonne("Poissons", r -> String.valueOf(r.captures)));
        table.getColumns().add(colonne("Poids (kg)", r -> r.poidsKg));
        table.getColumns().add(colonne("Latitude", r -> String.format(Locale.US, "%.4f", r.latitude)));
        table.getColumns().add(colonne("Longitude", r -> String.format(Locale.US, "%.4f", r.longitude)));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("Aucune drina"));
        table.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
        table.getSelectionModel().selectedItemProperty().addListener((obs, ancienne, ligne) -> {
            if (miseAJourEnCours || ligne == null) {
                return;
            }
            drinaSelectionnee = ligne.id;
            titreHistorique.setText("Historique - " + ligne.nom);
            historique.clear();
            client.demanderHistorique(drinaSelectionnee, 30);
        });

        ListView<String> listeHistorique = new ListView<>(historique);
        Label titreDrinas = new Label("Mes drinas");
        titreDrinas.setStyle("-fx-font-weight: bold;");
        titreHistorique.setStyle("-fx-font-weight: bold;");
        VBox gauche = new VBox(6, titreDrinas, table, titreHistorique, listeHistorique);
        gauche.setPadding(new Insets(6));
        VBox.setVgrow(table, Priority.ALWAYS);
        VBox.setVgrow(listeHistorique, Priority.ALWAYS);

        // --- notifications en direct
        ListView<String> listeNotifications = new ListView<>(notifications);
        listeNotifications.setCellFactory(lv -> new ListCell<String>() {
            @Override
            protected void updateItem(String texte, boolean vide) {
                super.updateItem(texte, vide);
                setText(vide ? null : texte);
                // espece rare : rouge et gras
                setStyle(!vide && texte.contains("ESPECE RARE")
                        ? "-fx-text-fill: #be1e1e; -fx-font-weight: bold;" : "");
            }
        });
        Label titreNotifications = new Label("Notifications en direct");
        titreNotifications.setStyle("-fx-font-weight: bold;");
        VBox droite = new VBox(6, titreNotifications, listeNotifications);
        droite.setPadding(new Insets(6));
        VBox.setVgrow(listeNotifications, Priority.ALWAYS);

        SplitPane centre = new SplitPane(gauche, droite);
        centre.setDividerPositions(0.55);

        Label etat = new Label("Connecte a " + hote);
        etat.setPadding(new Insets(4, 10, 4, 10));

        BorderPane racine = new BorderPane();
        racine.setTop(haut);
        racine.setCenter(centre);
        racine.setBottom(etat);

        stage.setTitle("Drina intelligente - " + nomProprietaire);
        stage.setOnCloseRequest(e -> client.close());
        stage.setScene(new Scene(racine, 1000, 580));

        client.addListener(this);
        client.demanderDrinas();
    }

    private static TableColumn<DrinaRow, String> colonne(String titre, Function<DrinaRow, String> valeur) {
        TableColumn<DrinaRow, String> c = new TableColumn<>(titre);
        c.setCellValueFactory(donnee -> new SimpleStringProperty(valeur.apply(donnee.getValue())));
        c.setSortable(false);
        return c;
    }

    // ---------------------------------------------------------------- messages du serveur

    @Override
    public void onMessage(JsonNode message) {
        String type = message.path("type").asText();
        switch (type) {
            case "drinas":
                afficherDrinas(message.path("drinas"));
                break;
            case "historique":
                if (message.path("drinaId").asInt(-1) == drinaSelectionnee) {
                    historique.clear();
                    for (JsonNode c : message.path("captures")) {
                        historique.add(GatewayClient.formater(c));
                    }
                }
                break;
            case "capture":
                ajouterNotification(message);
                client.demanderDrinas(); // met a jour les compteurs
                if (message.path("drinaId").asInt(-1) == drinaSelectionnee) {
                    client.demanderHistorique(drinaSelectionnee, 30);
                }
                break;
            case "error":
                alerte(Alert.AlertType.WARNING, message.path("message").asText());
                break;
            default:
                break;
        }
    }

    @Override
    public void onDisconnected() {
        alerte(Alert.AlertType.WARNING, "Connexion au serveur perdue.");
        retourConnexion();
    }

    private void afficherDrinas(JsonNode tableau) {
        miseAJourEnCours = true;
        try {
            DrinaRow aSelectionner = null;
            ObservableList<DrinaRow> nouvelles = FXCollections.observableArrayList();
            for (JsonNode d : tableau) {
                DrinaRow ligne = new DrinaRow(d);
                nouvelles.add(ligne);
                if (ligne.id == drinaSelectionnee) {
                    aSelectionner = ligne;
                }
            }
            lignes.setAll(nouvelles);
            if (aSelectionner != null) {
                table.getSelectionModel().select(aSelectionner);
            }
        } finally {
            miseAJourEnCours = false;
        }
    }

    private void ajouterNotification(JsonNode capture) {
        notifications.add(0, GatewayClient.formater(capture)); // la plus recente en haut
        if (notifications.size() > MAX_NOTIFICATIONS) {
            notifications.remove(notifications.size() - 1);
        }
        if (capture.path("rare").asBoolean(false)) {
            java.awt.Toolkit.getDefaultToolkit().beep();
        }
    }

    // ---------------------------------------------------------------- actions

    private void ouvrirCarte() {
        DrinaRow ligne = table.getSelectionModel().getSelectedItem();
        if (ligne == null) {
            alerte(Alert.AlertType.INFORMATION, "Selectionnez d'abord une drina.");
            return;
        }
        String lat = String.format(Locale.US, "%.5f", ligne.latitude);
        String lon = String.format(Locale.US, "%.5f", ligne.longitude);
        hostServices.showDocument("https://www.openstreetmap.org/?mlat=" + lat + "&mlon=" + lon
                + "#map=15/" + lat + "/" + lon);
    }

    private void retourConnexion() {
        client.close();
        LoginView.afficher(stage, hostServices);
    }

    private void alerte(Alert.AlertType type, String texte) {
        Alert alerte = new Alert(type, texte);
        alerte.setHeaderText(null);
        alerte.showAndWait();
    }

    /** Une ligne du tableau (donnees d'une drina). */
    private static final class DrinaRow {
        final int id;
        final String nom;
        final int captures;
        final String poidsKg;
        final double latitude;
        final double longitude;

        DrinaRow(JsonNode d) {
            this.id = d.path("id").asInt();
            this.nom = d.path("nom").asText();
            this.captures = d.path("captures").asInt();
            this.poidsKg = String.format(Locale.US, "%.1f", d.path("poidsGrammes").asLong() / 1000.0);
            this.latitude = d.path("latitude").asDouble();
            this.longitude = d.path("longitude").asDouble();
        }
    }
}
