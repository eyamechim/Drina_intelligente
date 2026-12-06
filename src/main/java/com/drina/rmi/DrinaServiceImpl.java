package com.drina.rmi;

import com.drina.model.Capture;
import com.drina.model.Espece;
import com.drina.server.CaptureStore;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;
import java.util.Map;

/**
 * Implementation cote serveur. Extends UnicastRemoteObject : l'objet est exporte
 * automatiquement et peut recevoir des appels distants (le "skeleton" est genere par la JVM).
 */
public class DrinaServiceImpl extends UnicastRemoteObject implements DrinaService {

    private static final long serialVersionUID = 1L;

    private final transient CaptureStore store;

    public DrinaServiceImpl(CaptureStore store) throws RemoteException {
        super(DrinaService.PORT); // port fixe (meme que le Registry) : necessaire derriere Docker
        this.store = store;
    }

    @Override
    public int getTotalCaptures() {
        return store.getTotal();
    }

    @Override
    public long getPoidsTotalGrammes() {
        return store.getPoidsTotalGrammes();
    }

    @Override
    public Map<Espece, Integer> getStatsParEspece() {
        return store.statsParEspece();
    }

    @Override
    public Map<Integer, Integer> getStatsParDrina() {
        return store.statsParDrina();
    }

    @Override
    public List<Capture> getDernieresCaptures(int n) {
        return store.dernieres(n);
    }
}
