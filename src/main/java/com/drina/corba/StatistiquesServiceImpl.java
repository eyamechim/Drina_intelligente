package com.drina.corba;

import com.drina.model.Espece;
import com.drina.server.CaptureStore;
import drina.StatEspece;
import drina.StatistiquesServicePOA;

import java.util.Map;

/** Servant CORBA : reutilise le CaptureStore du serveur central (meme source que le service RMI). */
public class StatistiquesServiceImpl extends StatistiquesServicePOA {

    private final CaptureStore store;

    public StatistiquesServiceImpl(CaptureStore store) {
        this.store = store;
    }

    @Override
    public StatEspece[] getStatistiquesCaptures() {
        Map<Espece, Integer> stats = store.statsParEspece();
        StatEspece[] resultat = new StatEspece[stats.size()];
        int i = 0;
        for (Map.Entry<Espece, Integer> e : stats.entrySet()) {
            resultat[i++] = new StatEspece(e.getKey().getLabel(), e.getValue());
        }
        return resultat;
    }

    @Override
    public int getTotalCaptures() {
        return store.getTotal();
    }
}
