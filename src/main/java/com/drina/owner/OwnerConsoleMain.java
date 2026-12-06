package com.drina.owner;

import com.drina.jms.JndiResources;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.JMSException;
import javax.jms.MessageConsumer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;
import java.util.concurrent.CountDownLatch;

/**
 * Application du proprietaire (version console, remplacee par une GUI Swing a la Marhla 4).
 * S'abonne au Topic "captures" et affiche chaque notification.
 *
 * Usage : OwnerConsoleMain [selecteur JMS]
 *   ex : "drinaId = 2"      -> seulement la drina 2
 *   ex : "rare = true"      -> seulement les especes rares
 *   ex : "poidsGrammes > 1000"
 */
public class OwnerConsoleMain {

    public static void main(String[] args) throws Exception {
        String selector = args.length > 0 ? args[0] : null;

        ConnectionFactory factory =
                JndiResources.lookup(JndiResources.CONNECTION_FACTORY, ConnectionFactory.class);
        Topic topic = JndiResources.lookup(JndiResources.TOPIC_CAPTURES, Topic.class);

        Connection connection = factory.createConnection();
        Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        MessageConsumer consumer = session.createConsumer(topic, selector);

        consumer.setMessageListener(message -> {
            try {
                if (message instanceof TextMessage) {
                    System.out.println("[Notification] " + ((TextMessage) message).getText());
                }
            } catch (JMSException e) {
                System.err.println("[Owner] message illisible : " + e.getMessage());
            }
        });
        connection.start();
        System.out.println("[Owner] abonne au topic 'captures'"
                + (selector != null ? " (filtre : " + selector + ")" : "") + " - en attente...");

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                connection.close();
            } catch (JMSException ignored) {
                // arret du programme
            }
        }));
        new CountDownLatch(1).await(); // garde le programme actif
    }
}
