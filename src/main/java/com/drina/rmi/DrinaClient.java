package com.drina.rmi;

import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/** Cote client : recupere le stub du service via le Registry. Reutilise par la GUI (Marhla 4). */
public final class DrinaClient {

    private DrinaClient() { }

    public static DrinaService connect(String host) throws RemoteException, NotBoundException {
        Registry registry = LocateRegistry.getRegistry(host, DrinaService.PORT);
        return (DrinaService) registry.lookup(DrinaService.NOM);
    }
}
