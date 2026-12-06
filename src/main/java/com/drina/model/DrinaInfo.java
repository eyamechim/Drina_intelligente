package com.drina.model;

/** Une drina enregistree : appartient a un proprietaire et a une position GPS. */
public class DrinaInfo {

    private final int id;
    private final int ownerId;
    private final String nom;
    private final double latitude;
    private final double longitude;

    public DrinaInfo(int id, int ownerId, String nom, double latitude, double longitude) {
        this.id = id;
        this.ownerId = ownerId;
        this.nom = nom;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public int getId() { return id; }
    public int getOwnerId() { return ownerId; }
    public String getNom() { return nom; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
}
