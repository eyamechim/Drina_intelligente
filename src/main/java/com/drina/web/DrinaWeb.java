package com.drina.web;

import com.drina.model.DrinaInfo;

/**
 * Drina vue par le site : la {@link DrinaInfo} d'origine (id, proprietaire, nom, GPS)
 * plus les informations de personnalisation (description, couleur, materiau, sonde simulee). Immuable.
 */
public final class DrinaWeb {

    public static final String COULEUR_PAR_DEFAUT = "#9d0221";
    public static final String MATERIAU_PAR_DEFAUT = "Palmes";

    private final DrinaInfo info;
    private final String description;
    private final String couleur;
    private final String materiau;
    private final boolean simulee;
    private final long creeLe;
    private final int seuil;
    private final long recuperationLe;
    private final long alerteLe;

    public static final int SEUIL_PAR_DEFAUT = 10;

    public DrinaWeb(DrinaInfo info, String description, String couleur, String materiau, boolean simulee, long creeLe) {
        this(info, description, couleur, materiau, simulee, creeLe, SEUIL_PAR_DEFAUT, creeLe, 0);
    }

    public DrinaWeb(DrinaInfo info, String description, String couleur, String materiau, boolean simulee, long creeLe,
                    int seuil, long recuperationLe, long alerteLe) {
        this.info = info;
        this.description = description;
        this.couleur = couleur;
        this.materiau = materiau;
        this.simulee = simulee;
        this.creeLe = creeLe;
        this.seuil = seuil;
        this.recuperationLe = recuperationLe;
        this.alerteLe = alerteLe;
    }

    public DrinaWeb avecDetails(String nom, String description, double lat, double lon, String couleur, String materiau) {
        return new DrinaWeb(new DrinaInfo(info.getId(), info.getOwnerId(), nom, lat, lon),
                description, couleur, materiau, simulee, creeLe, seuil, recuperationLe, alerteLe);
    }

    public DrinaWeb avecSimulee(boolean simulee) {
        return new DrinaWeb(info, description, couleur, materiau, simulee, creeLe, seuil, recuperationLe, alerteLe);
    }

    /** Change le seuil d'alerte ; l'alerte deja envoyee est annulee (elle sera reevaluee avec le nouveau seuil). */
    public DrinaWeb avecSeuil(int seuil) {
        return new DrinaWeb(info, description, couleur, materiau, simulee, creeLe, seuil, recuperationLe,
                seuil == this.seuil ? alerteLe : 0);
    }

    /** La drina vient d'etre declaree "prete a recuperer" (alerte envoyee). */
    public DrinaWeb avecAlerte(long instant) {
        return new DrinaWeb(info, description, couleur, materiau, simulee, creeLe, seuil, recuperationLe, instant);
    }

    /** Le proprietaire a recupere la drina : un nouveau cycle de remplissage commence. */
    public DrinaWeb avecRecuperation(long instant) {
        return new DrinaWeb(info, description, couleur, materiau, simulee, creeLe, seuil, instant, 0);
    }

    /** La DrinaInfo d'origine, pour les classes existantes. */
    public DrinaInfo info() { return info; }
    public int getId() { return info.getId(); }
    public int getOwnerId() { return info.getOwnerId(); }
    public String getNom() { return info.getNom(); }
    public double getLatitude() { return info.getLatitude(); }
    public double getLongitude() { return info.getLongitude(); }
    public String getDescription() { return description; }
    public String getCouleur() { return couleur; }
    public String getMateriau() { return materiau; }
    /** true : la sonde est simulee par le serveur (sinon : sonde externe, ex. SimulatorMain). */
    public boolean isSimulee() { return simulee; }
    public long getCreeLe() { return creeLe; }
    /** Nombre de poissons a partir duquel le proprietaire est prevenu. */
    public int getSeuil() { return seuil; }
    /** Debut du cycle de remplissage en cours (derniere recuperation, ou creation de la drina). */
    public long getRecuperationLe() { return recuperationLe; }
    /** Instant de l'alerte "prete a recuperer" du cycle en cours, 0 si pas encore prete. */
    public long getAlerteLe() { return alerteLe; }
    public boolean isPrete() { return alerteLe > 0; }
}
