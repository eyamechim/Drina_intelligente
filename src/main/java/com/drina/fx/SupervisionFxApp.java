package com.drina.fx;

import com.drina.jms.CaptureSubscriber;
import com.drina.model.Espece;
import com.drina.rmi.DrinaClient;
import com.drina.rmi.DrinaService;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import javax.jms.JMSException;
import javax.naming.NamingException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Supervision GLOBALE (toutes les drinas) :
 *  - notifications en direct recues par JMS (Topic), filtrables par selecteur JMS ;
 *  - statistiques demandees au serveur par RMI toutes les 3 secondes, avec histogrammes.
 */
public class SupervisionFxApp extends Application {

    private static final int MAX_NOTIFICATIONS = 200;
    private static final double PERIODE_STATS_SECONDES = 3;

    private static final String[] FILTRES = {
        "Toutes les captures", "Especes rares seulement", "Poids superieur a 1 kg"
    };
    private static final String[] SELECTEURS = {
        null, "rare = true", "poidsGrammes > 1000"
    };

    private final ObservableList<String> notifications = FXCollections.observableArrayList();
    private final Label totalLabel = new Label("Total : -");
    private final Label poidsLabel = new Label("Poids total : -");
    private final Label jmsLabel = new Label("JMS : connexion...");
    private final Label rmiLabel = new Label("RMI : connexion...");
    private final BarChart<String, Number> chartEspeces = creerHistogramme("Captures par espece");
    private final BarChart<String, Number> chartDrinas = creerHistogramme("Captures par drina");

    private String hote = "localhost";
    private CaptureSubscriber subscriber;
    private volatile DrinaService service;
    private boolean rafraichissementEnCours = false; // accede uniquement depuis le thread JavaFX

    @Override
    public void start(Stage stage) {
        List<String> args = getParameters().getRaw();
        if (!args.isEmpty()) {
            hote = args.get(0);
        }

        // --- barre du haut : filtre + bouton
        ComboBox<String> filtre = new ComboBox<>(FXCollections.observableArrayList(FILTRES));
        filtre.getSelectionModel().selectFirst();
        filtre.setOnAction(e -> changerFiltre(filtre.getSelectionModel().getSelectedIndex()));
        Button actualiser = new Button("Actualiser les statistiques");
        actualiser.setOnAction(e -> rafraichirStats());
        Button statsCorba = new Button("Statistiques (CORBA)");
        statsCorba.setOnAction(e -> afficherStatsCorba());
        HBox haut = new HBox(10, new Label("Filtre des notifications :"), filtre, actualiser, statsCorba);
        haut.setAlignment(Pos.CENTER_LEFT);
        haut.setPadding(new Insets(10));

        // --- notifications (gauche)
        ListView<String> liste = new ListView<>(notifications);
        liste.setCellFactory(lv -> new ListCell<String>() {
            @Override
            protected void updateItem(String texte, boolean vide) {
                super.updateItem(texte, vide);
                setText(vide ? null : texte);
                setStyle(!vide && texte.contains("ESPECE RARE")
                        ? "-fx-text-fill: #be1e1e; -fx-font-weight: bold;" : "");
            }
        });
        Label titreNotifications = new Label("Notifications en direct (JMS)");
        titreNotifications.setStyle("-fx-font-weight: bold;");
        VBox gauche = new VBox(6, titreNotifications, liste);
        gauche.setPadding(new Insets(6));
        VBox.setVgrow(liste, Priority.ALWAYS);

        // --- statistiques (droite)
        totalLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        poidsLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        Label titreStats = new Label("Statistiques (RMI)");
        titreStats.setStyle("-fx-font-weight: bold;");
        VBox droite = new VBox(6, titreStats, totalLabel, poidsLabel, chartEspeces, chartDrinas);
        droite.setPadding(new Insets(6));
        VBox.setVgrow(chartEspeces, Priority.ALWAYS);
        VBox.setVgrow(chartDrinas, Priority.ALWAYS);

        SplitPane centre = new SplitPane(gauche, droite);
        centre.setDividerPositions(0.45);

        HBox etat = new HBox(24, jmsLabel, rmiLabel);
        etat.setPadding(new Insets(4, 10, 4, 10));

        BorderPane racine = new BorderPane();
        racine.setTop(haut);
        racine.setCenter(centre);
        racine.setBottom(etat);

        stage.setTitle("Drina intelligente - Supervision globale");
        stage.setScene(new Scene(racine, 1000, 620));
        stage.setOnCloseRequest(e -> {
            if (subscriber != null) {
                subscriber.close();
            }
        });
        stage.show();

        demarrerJms();
        demarrerStats();
    }

    // ---------------------------------------------------------------- JMS (notifications live)

    private void demarrerJms() {
        try {
            subscriber = new CaptureSubscriber(this::ajouterNotification);
            subscriber.subscribe(null);
            jmsLabel.setText("JMS : connecte (topic 'captures')");
        } catch (NamingException | JMSException e) {
            jmsLabel.setText("JMS : indisponible (" + e.getMessage() + ")");
        }
    }

    private void changerFiltre(int index) {
        if (subscriber == null || index < 0) {
            return;
        }
        try {
            subscriber.subscribe(SELECTEURS[index]);
            jmsLabel.setText("JMS : connecte - filtre : " + FILTRES[index]);
        } catch (JMSException e) {
            jmsLabel.setText("JMS : erreur de filtre (" + e.getMessage() + ")");
        }
    }

    /** Appelee par le thread JMS : on repasse sur le thread JavaFX avant de toucher a l'interface. */
    private void ajouterNotification(String texte, boolean rare) {
        Platform.runLater(() -> {
            notifications.add(0, texte);
            if (notifications.size() > MAX_NOTIFICATIONS) {
                notifications.remove(notifications.size() - 1);
            }
            if (rare) {
                java.awt.Toolkit.getDefaultToolkit().beep();
            }
        });
    }

    // ---------------------------------------------------------------- RMI (statistiques)

    private void demarrerStats() {
        rafraichirStats();
        Timeline minuteur = new Timeline(new KeyFrame(Duration.seconds(PERIODE_STATS_SECONDES),
                e -> rafraichirStats()));
        minuteur.setCycleCount(Animation.INDEFINITE);
        minuteur.play();
    }

    private void rafraichirStats() {
        if (rafraichissementEnCours) {
            return; // l'appel precedent n'est pas fini
        }
        rafraichissementEnCours = true;
        Task<Stats> tache = new Task<Stats>() {
            @Override
            protected Stats call() throws Exception { // appels RMI : hors du thread JavaFX
                DrinaService s = service;
                if (s == null) {
                    s = DrinaClient.connect(hote);
                    service = s;
                }
                return new Stats(s.getTotalCaptures(), s.getPoidsTotalGrammes(),
                        s.getStatsParEspece(), s.getStatsParDrina());
            }
        };
        tache.setOnSucceeded(e -> {
            rafraichissementEnCours = false;
            afficherStats(tache.getValue());
            rmiLabel.setText("RMI : connecte a " + hote);
        });
        tache.setOnFailed(e -> {
            rafraichissementEnCours = false;
            service = null; // on retentera la connexion au prochain cycle
            rmiLabel.setText("RMI : indisponible (" + tache.getException().getMessage() + ")");
        });
        Thread t = new Thread(tache, "rmi-stats");
        t.setDaemon(true);
        t.start();
    }

    /** Demande les captures par espece au serveur central via CORBA (IIOP), hors du thread JavaFX. */
    private void afficherStatsCorba() {
        Task<Map<String, Integer>> tache = new Task<Map<String, Integer>>() {
            @Override
            protected Map<String, Integer> call() throws Exception {
                return com.drina.corba.CorbaStatsClient.getStatistiquesCaptures();
            }
        };
        tache.setOnSucceeded(e -> {
            StringBuilder texte = new StringBuilder();
            for (Map.Entry<String, Integer> en : tache.getValue().entrySet()) {
                texte.append(en.getKey()).append(" : ").append(en.getValue()).append('\n');
            }
            javafx.scene.control.Alert a = new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.INFORMATION,
                    texte.length() == 0 ? "Aucune capture." : texte.toString());
            a.setHeaderText("Captures par espece (CORBA / IIOP)");
            a.show();
        });
        tache.setOnFailed(e -> {
            javafx.scene.control.Alert a = new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.ERROR,
                    "CORBA indisponible : " + tache.getException());
            a.show();
        });
        Thread t = new Thread(tache, "corba-stats");
        t.setDaemon(true);
        t.start();
    }

    private void afficherStats(Stats s) {
        totalLabel.setText("Total : " + s.total + " poissons");
        poidsLabel.setText(String.format("Poids total : %.1f kg", s.poidsGrammes / 1000.0));

        Map<String, Integer> parEspece = new LinkedHashMap<>();
        for (Map.Entry<Espece, Integer> e : s.parEspece.entrySet()) {
            parEspece.put(e.getKey().getLabel(), e.getValue());
        }
        Map<String, Integer> parDrina = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> e : s.parDrina.entrySet()) {
            parDrina.put("Drina " + e.getKey(), e.getValue());
        }
        remplir(chartEspeces, parEspece);
        remplir(chartDrinas, parDrina);
    }

    // ---------------------------------------------------------------- histogrammes

    private static BarChart<String, Number> creerHistogramme(String titre) {
        CategoryAxis axeX = new CategoryAxis();
        NumberAxis axeY = new NumberAxis();
        axeY.setMinorTickVisible(false);
        // axe des ordonnees : uniquement des entiers (on compte des poissons)
        axeY.setTickLabelFormatter(new NumberAxis.DefaultFormatter(axeY) {
            @Override
            public String toString(Number valeur) {
                double v = valeur.doubleValue();
                return v == Math.rint(v) ? String.valueOf((int) v) : "";
            }
        });
        BarChart<String, Number> graphique = new BarChart<>(axeX, axeY);
        graphique.setTitle(titre);
        graphique.setLegendVisible(false);
        graphique.setAnimated(false);
        return graphique;
    }

    private static void remplir(BarChart<String, Number> graphique, Map<String, Integer> donnees) {
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        for (Map.Entry<String, Integer> e : donnees.entrySet()) {
            serie.getData().add(new XYChart.Data<String, Number>(e.getKey(), e.getValue()));
        }
        graphique.getData().clear();
        graphique.getData().add(serie);
    }

    private static final class Stats {
        final int total;
        final long poidsGrammes;
        final Map<Espece, Integer> parEspece;
        final Map<Integer, Integer> parDrina;

        Stats(int total, long poidsGrammes, Map<Espece, Integer> parEspece, Map<Integer, Integer> parDrina) {
            this.total = total;
            this.poidsGrammes = poidsGrammes;
            this.parEspece = parEspece;
            this.parDrina = parDrina;
        }
    }
}
