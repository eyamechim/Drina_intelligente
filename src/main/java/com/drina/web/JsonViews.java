package com.drina.web;

import com.drina.model.Capture;
import com.drina.model.Espece;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Construit les objets JSON renvoyes par l'API (un seul endroit pour le format des donnees). */
public final class JsonViews {

    public static final ObjectMapper MAPPER = new ObjectMapper();

    /** Une drina sans capture depuis plus de 2 minutes est consideree "en veille". */
    static final long DELAI_EN_LIGNE_MS = 120_000;

    private JsonViews() { }

    public static ObjectNode owner(Compte o) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("id", o.getId());
        n.put("nom", o.getNom());
        n.put("email", o.getEmail());
        n.put("creeLe", o.getCreeLe());
        return n;
    }

    public static ObjectNode capture(Capture c, DrinaWeb drina) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("drinaId", c.getDrinaId());
        n.put("drinaNom", drina != null ? drina.getNom() : "?");
        n.put("couleur", drina != null ? drina.getCouleur() : DrinaWeb.COULEUR_PAR_DEFAUT);
        n.put("espece", c.getEspece().name());
        n.put("especeLabel", c.getEspece().getLabel());
        n.put("poidsGrammes", c.getPoidsGrammes());
        n.put("timestamp", c.getTimestamp());
        n.put("rare", c.getEspece().isRare());
        return n;
    }

    public static ArrayNode catalogueEspeces() {
        ArrayNode a = MAPPER.createArrayNode();
        for (Espece e : Espece.values()) {
            ObjectNode n = a.addObject();
            n.put("code", e.name());
            n.put("label", e.getLabel());
            n.put("rare", e.isRare());
            n.put("poidsMin", e.getPoidsMin());
            n.put("poidsMax", e.getPoidsMax());
        }
        return a;
    }

    /** "en_ligne" : sonde active ou capture recente ; "en_veille" : captures anciennes ; "hors_ligne" : aucun signal. */
    public static String etat(boolean sondeActive, long derniereCapture, long maintenant) {
        if (sondeActive || (derniereCapture > 0 && maintenant - derniereCapture <= DELAI_EN_LIGNE_MS)) {
            return "en_ligne";
        }
        return derniereCapture > 0 ? "en_veille" : "hors_ligne";
    }

    /** Fiche resumee d'une drina (liste, cartes du tableau de bord). */
    public static ObjectNode drinaResume(DrinaWeb d, WebCaptureStore.Resume r, boolean sondeActive, long maintenant) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("id", d.getId());
        n.put("nom", d.getNom());
        n.put("description", d.getDescription());
        n.put("latitude", d.getLatitude());
        n.put("longitude", d.getLongitude());
        n.put("couleur", d.getCouleur());
        n.put("materiau", d.getMateriau());
        n.put("simulee", d.isSimulee());
        n.put("creeLe", d.getCreeLe());
        n.put("sondeActive", sondeActive);
        n.put("etat", etat(sondeActive, r.derniereCapture, maintenant));
        n.put("captures", r.total);
        n.put("poidsGrammes", r.poidsGrammes);
        n.put("rares", r.rares);
        n.put("derniereHeure", r.derniereHeure);
        if (r.derniereCapture > 0) {
            n.put("derniereCapture", r.derniereCapture);
        } else {
            n.putNull("derniereCapture");
        }
        if (r.plusGros != null) {
            ObjectNode g = n.putObject("plusGros");
            g.put("espece", r.plusGros.getEspece().name());
            g.put("especeLabel", r.plusGros.getEspece().getLabel());
            g.put("poidsGrammes", r.plusGros.getPoidsGrammes());
            g.put("timestamp", r.plusGros.getTimestamp());
        } else {
            n.putNull("plusGros");
        }
        return n;
    }

    /** Repartition par espece (triee de la plus frequente a la moins frequente). */
    public static ArrayNode especes(WebCaptureStore.Resume r) {
        List<Map.Entry<Espece, int[]>> liste = new ArrayList<>(r.especes.entrySet());
        liste.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));
        ArrayNode a = MAPPER.createArrayNode();
        for (Map.Entry<Espece, int[]> e : liste) {
            ObjectNode n = a.addObject();
            n.put("code", e.getKey().name());
            n.put("label", e.getKey().getLabel());
            n.put("rare", e.getKey().isRare());
            n.put("nombre", e.getValue()[0]);
            n.put("poidsGrammes", e.getValue()[1]);
        }
        return a;
    }

    public static ArrayNode tranches(List<WebCaptureStore.Tranche> tranches) {
        ArrayNode a = MAPPER.createArrayNode();
        for (WebCaptureStore.Tranche t : tranches) {
            ObjectNode n = a.addObject();
            n.put("t", t.debut);
            n.put("nombre", t.nombre);
            n.put("poidsGrammes", t.poidsGrammes);
        }
        return a;
    }
}
