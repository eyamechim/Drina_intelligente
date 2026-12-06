package com.drina.web;

import java.util.Locale;
import java.util.Random;

/**
 * Messages d'alerte en dialecte tunisien (ecrit en lettres latines, comme sur un telephone : 3 = ع, 7 = ح, 9 = ق, 5 = خ).
 * Plusieurs variantes par situation, tirees au hasard, pour que les alertes ne se ressemblent pas toutes.
 */
public final class MessagesTunisien {

    private static final Random RANDOM = new Random();

    private static final String[] PRETE = {
        "«%1$s» malyena bil hwitet  (%3$s).",
        "«%1$s» drina melyena . Ija hezha 9bal ma yharbou ! 🐟",
        "«%1$s» ma3adech fiha blasa : %2$d 7out (%3$s) ! Yezzi men el 9a3da, 5ouz el 9arib w jri ! 🚤",
    };

    private static final String[] PRESQUE = {
        "Sbar ya wkhaya, «%1$s» drintk krib tetmla  : %2$d/%4$d 7out (%3$s).  👀",
    };

    private static final String[] RECUPEREE = {
        "«%1$s» wallet fer8a w hathra lel marra el jayya ! ",
    };

    /** Message de l'alerte "De3ech" (poisson predateur dans la drina) : texte fixe, comme demande. */
    public static final String DE3ECH = "Ya wkhaya, rod belek ala hwayetek ! 😂";

    private MessagesTunisien() { }

    /** Phrase d'ouverture de l'alerte "drina prete" : toujours la meme, suivie d'une variante qui change. */
    public static final String PRETE_TITRE = "Ya wkhaya, ija hez drintek ! 🎣😂";

    public static String pret(String nom, int captures, long poidsG, int rares) {
        String m = PRETE_TITRE + " " + String.format(Locale.ROOT, choisir(PRETE), nom, captures, poids(poidsG));
        return rares > 0 ? m + " ⭐ Fiha merou rare, ya 3winti !" : m;
    }

    /** Alerte Msiba (drina deplacee ou volee) : le texte demande, avec la distance a la place des "...". */
    public static String msiba(long metres) {
        return "Ya wkhaya, rod belek! Fama chkoun hazlek drintek, rahi be3det " + metres + " m ! 😱";
    }

    public static String de3echRetire(String nom, int sauves) {
        return String.format(Locale.ROOT, choisir(DE3ECH_RETIRE), nom, sauves);
    }

    private static final String[] DE3ECH_RETIRE = {
        "Sa7a ya batal ! El De3ech tna77a men «%1$s» ! 🐟🎉",
        "Bravo ya wkhaya ! «%1$s» wallet safe , el De3ech barra w %2$d hwitetek safe! 😎",
    };

    public static String presque(String nom, int captures, long poidsG, int seuil) {
        return String.format(Locale.ROOT, choisir(PRESQUE), nom, captures, poids(poidsG), seuil);
    }

    public static String recuperee(String nom, int captures, long poidsG) {
        return String.format(Locale.ROOT, choisir(RECUPEREE), nom, captures, poids(poidsG));
    }

    private static String choisir(String[] variantes) {
        return variantes[RANDOM.nextInt(variantes.length)];
    }

    static String poids(long g) {
        return g < 1000 ? g + " g" : String.format(Locale.FRANCE, "%.2f kg", g / 1000.0);
    }
}
