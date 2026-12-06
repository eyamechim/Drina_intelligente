package com.drina.rmi;

import com.drina.model.Capture;
import com.drina.model.Espece;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.Map;

/**
 * Interface DISTANTE : ce que le proprietaire peut demander au serveur.
 * Tout ce qui traverse le reseau (Capture, Espece, Map, List) doit etre Serializable.
 * Chaque methode doit declarer RemoteException.
 */
public interface DrinaService extends Remote {

    String NOM = "DrinaService"; // nom d'enregistrement dans le Registry
    int PORT = 1099;             // port par defaut du Registry RMI

    int getTotalCaptures() throws RemoteException;

    long getPoidsTotalGrammes() throws RemoteException;

    Map<Espece, Integer> getStatsParEspece() throws RemoteException;

    Map<Integer, Integer> getStatsParDrina() throws RemoteException;

    List<Capture> getDernieresCaptures(int n) throws RemoteException;
}
