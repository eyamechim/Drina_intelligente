package com.drina.owner;

import com.drina.model.Capture;
import com.drina.model.Espece;
import com.drina.rmi.DrinaClient;
import com.drina.rmi.DrinaService;

import java.rmi.RemoteException;
import java.util.Map;
import java.util.Scanner;

/**
 * Client RMI en console : le proprietaire interroge le serveur (statistiques, historique).
 * Usage : StatsConsoleMain [hoteServeur]
 */
public class StatsConsoleMain {

    public static void main(String[] args) throws Exception {
        String hote = args.length > 0 ? args[0] : "localhost";
        DrinaService service = DrinaClient.connect(hote);
        System.out.println("[Owner] connecte au service RMI sur " + hote);

        Scanner scanner = new Scanner(System.in);
        boolean continuer = true;
        while (continuer) {
            System.out.println("\n1) Total des captures   2) Stats par espece   3) Stats par drina"
                    + "   4) 10 dernieres captures   0) Quitter");
            System.out.print("> ");
            String choix = scanner.nextLine().trim();
            try {
                switch (choix) {
                    case "1":
                        System.out.println("Total : " + service.getTotalCaptures() + " poissons, "
                                + service.getPoidsTotalGrammes() / 1000.0 + " kg");
                        break;
                    case "2":
                        for (Map.Entry<Espece, Integer> e : service.getStatsParEspece().entrySet()) {
                            System.out.println(e.getKey().getLabel() + " : " + e.getValue());
                        }
                        break;
                    case "3":
                        for (Map.Entry<Integer, Integer> e : service.getStatsParDrina().entrySet()) {
                            System.out.println("Drina #" + e.getKey() + " : " + e.getValue());
                        }
                        break;
                    case "4":
                        for (Capture c : service.getDernieresCaptures(10)) {
                            System.out.println(c);
                        }
                        break;
                    case "0":
                        continuer = false;
                        break;
                    default:
                        System.out.println("Choix invalide.");
                }
            } catch (RemoteException e) {
                System.err.println("Erreur RMI : " + e.getMessage());
            }
        }
    }
}
