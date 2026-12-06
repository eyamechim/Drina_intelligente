package com.drina.corba;

import drina.StatEspece;
import drina.StatistiquesService;
import drina.StatistiquesServiceHelper;
import org.omg.CORBA.ORB;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cote client (JavaFX ou console) : lit l'IOR publie par le serveur, obtient le stub CORBA
 * et appelle getStatistiquesCaptures() a distance (IIOP).
 * L'IOR vient de -Ddrina.ior=<fichier ou IOR:...> (defaut : drina-stats.ior dans le dossier courant).
 * Pour un serveur sur une autre machine : copier le fichier IOR ou passer l'IOR en parametre.
 */
public final class CorbaStatsClient {

    private CorbaStatsClient() { }

    /** Nombre de captures par espece (libelle -> nombre), obtenu via CORBA. */
    public static Map<String, Integer> getStatistiquesCaptures() throws IOException {
        ORB orb = ORB.init(new String[0], null);
        try {
            StatistiquesService service = StatistiquesServiceHelper.narrow(orb.string_to_object(lireIor()));
            Map<String, Integer> resultat = new LinkedHashMap<>();
            for (StatEspece s : service.getStatistiquesCaptures()) {
                resultat.put(s.espece, s.nombre);
            }
            return resultat;
        } finally {
            orb.destroy();
        }
    }

    private static String lireIor() throws IOException {
        String source = System.getProperty("drina.ior", "drina-stats.ior");
        if (source.startsWith("IOR:") || source.startsWith("corbaloc:")) {
            return source;
        }
        return new String(Files.readAllBytes(Paths.get(source)), StandardCharsets.US_ASCII).trim();
    }

    /** Test en console : java com.drina.corba.CorbaStatsClient */
    public static void main(String[] args) throws Exception {
        System.out.println("[CORBA] statistiques par espece : " + getStatistiquesCaptures());
    }
}
