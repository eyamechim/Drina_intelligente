package com.drina.corba;

import com.drina.server.CaptureStore;
import org.omg.CORBA.ORB;
import org.omg.PortableServer.POA;
import org.omg.PortableServer.POAHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Cote serveur central : demarre l'ORB, active le POA, publie le servant et ecrit son IOR
 * dans un fichier (le JDK n'a plus orbd depuis Java 11 : pas de service de noms integre).
 * Le client lit cet IOR et parle au servant en IIOP.
 */
public class CorbaServer {

    public static final int PORT = 1050;
    public static final String FICHIER_IOR = System.getProperty("drina.ior", "drina-stats.ior");

    private final CaptureStore store;
    private ORB orb;

    public CorbaServer(CaptureStore store) {
        this.store = store;
    }

    public void start() throws Exception {
        Properties props = new Properties();
        // port IIOP fixe (utile derriere Docker / pare-feu) ; ignore si l'ORB utilise un autre nom
        props.put("com.sun.CORBA.ORBServerPort", String.valueOf(PORT));
        props.put("org.omg.CORBA.ORBServerPort", String.valueOf(PORT));
        String hote = System.getProperty("drina.corba.host");
        if (hote != null) {
            props.put("com.sun.CORBA.ORBServerHost", hote);
        }
        orb = ORB.init(new String[0], props);

        POA rootPoa = POAHelper.narrow(orb.resolve_initial_references("RootPOA"));
        rootPoa.the_POAManager().activate();

        org.omg.CORBA.Object ref = rootPoa.servant_to_reference(new StatistiquesServiceImpl(store));
        String ior = orb.object_to_string(ref);
        Path chemin = Paths.get(FICHIER_IOR);
        Files.write(chemin, ior.getBytes(StandardCharsets.US_ASCII));

        Thread t = new Thread(() -> orb.run(), "corba-orb");
        t.setDaemon(true);
        t.start();
        System.out.println("[CORBA] service 'StatistiquesService' actif (IIOP, port " + PORT
                + "), IOR ecrit dans " + chemin.toAbsolutePath());
    }

    public void stop() {
        if (orb != null) {
            orb.shutdown(true);
            orb.destroy();
        }
        try {
            Files.deleteIfExists(Paths.get(FICHIER_IOR));
        } catch (IOException ignore) {
            // pas grave
        }
    }
}
