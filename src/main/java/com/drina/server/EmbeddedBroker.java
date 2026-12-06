package com.drina.server;

import org.apache.activemq.broker.BrokerService;

/**
 * Broker JMS (ActiveMQ) embarque dans le serveur : pas besoin d'installer ActiveMQ.
 * Ecoute en TCP sur le port 61616 (meme adresse que dans jndi.properties).
 */
public class EmbeddedBroker {

    private final BrokerService broker = new BrokerService();

    public void start() throws Exception {
        broker.setBrokerName("drina-broker");
        broker.setPersistent(false); // messages en memoire
        broker.setUseJmx(false);
        // Par defaut le broker n'ecoute que sur la machine locale. Dans Docker on passe
        // -Ddrina.broker.bind=0.0.0.0 pour que le port soit joignable depuis l'hote.
        String bind = System.getProperty("drina.broker.bind", "localhost");
        broker.addConnector("tcp://" + bind + ":61616");
        broker.start();
        System.out.println("[Broker] ActiveMQ demarre sur tcp://" + bind + ":61616");
    }

    public void stop() throws Exception {
        broker.stop();
    }
}
