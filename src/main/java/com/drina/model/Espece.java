package com.drina.model;

/**
 * Especes de poissons que la drina peut capturer (donnees simulees).
 * Le poids min/max sert au simulateur pour generer des valeurs realistes.
 */
public enum Espece {
    DORADE("Dorade", 200, 900, false),
    LOUP("Loup de mer", 300, 1500, false),
    PAGEOT("Pageot", 150, 700, false),
    MULET("Mulet", 200, 800, false),
    ROUGET("Rouget", 80, 300, false),
    SEICHE("Seiche", 150, 1200, false),
    MEROU("Merou", 1500, 6000, true); // espece rare -> alerte speciale plus tard

    private final String label;
    private final int poidsMin;
    private final int poidsMax;
    private final boolean rare;

    Espece(String label, int poidsMin, int poidsMax, boolean rare) {
        this.label = label;
        this.poidsMin = poidsMin;
        this.poidsMax = poidsMax;
        this.rare = rare;
    }

    public String getLabel() { return label; }
    public int getPoidsMin() { return poidsMin; }
    public int getPoidsMax() { return poidsMax; }
    public boolean isRare() { return rare; }
}
