package com.drina.simulator;

import java.util.ArrayList;
import java.util.List;

/**
 * Lance plusieurs drinas en parallele (un thread par drina).
 * Usage : SimulatorMain [hote] [port] [nbDrinas]
 */
public class SimulatorMain {

    public static void main(String[] args) throws Exception {
        String hote = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 9876;
        int nb = args.length > 2 ? Integer.parseInt(args[2]) : 3;

        List<DrinaSimulator> drinas = new ArrayList<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 1; i <= nb; i++) {
            DrinaSimulator d = new DrinaSimulator(i, hote, port);
            Thread t = new Thread(d, "drina-" + i);
            drinas.add(d);
            threads.add(t);
            t.start();
        }
        System.out.println(nb + " drina(s) demarree(s), envoi vers " + hote + ":" + port);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            drinas.forEach(DrinaSimulator::stop);
            threads.forEach(Thread::interrupt);
        }));
    }
}
