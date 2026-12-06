package com.drina.rmi;

import com.drina.server.CaptureStore;

import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

/** Cree le Registry RMI et y enregistre le service. */
public class RmiServer {

    private final CaptureStore store;
    private Registry registry;
    private DrinaServiceImpl service;

    public RmiServer(CaptureStore store) {
        this.store = store;
    }

    public void start() throws RemoteException {
        // Sur un PC avec plusieurs cartes reseau (VirtualBox, VPN...), RMI peut mettre une
        // mauvaise IP dans le stub. Par defaut on force localhost ; pour un client sur une
        // autre machine, lancer avec -Djava.rmi.server.hostname=<IP du serveur>.
        if (System.getProperty("java.rmi.server.hostname") == null) {
            System.setProperty("java.rmi.server.hostname", "localhost");
        }
        service = new DrinaServiceImpl(store);
        registry = LocateRegistry.createRegistry(DrinaService.PORT);
        registry.rebind(DrinaService.NOM, service);
        System.out.println("[RMI] service '" + DrinaService.NOM + "' enregistre (port " + DrinaService.PORT + ")");
    }

    public void stop() {
        try {
            registry.unbind(DrinaService.NOM);
            UnicastRemoteObject.unexportObject(service, true);
            UnicastRemoteObject.unexportObject(registry, true);
        } catch (RemoteException | NotBoundException e) {
            System.err.println("[RMI] erreur a l'arret : " + e.getMessage());
        }
    }
}
