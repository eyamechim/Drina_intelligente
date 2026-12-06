package com.drina.jms;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.JMSException;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.naming.NamingException;
import java.util.function.BiConsumer;

/**
 * Abonne JMS reutilisable (utilise par la GUI). Cache les details JMS :
 * le handler recoit simplement (texte de la notification, espece rare ?).
 * On peut changer de filtre (selecteur JMS) a chaud avec subscribe(...).
 */
public class CaptureSubscriber implements AutoCloseable {

    private final Connection connection;
    private final Topic topic;
    private final BiConsumer<String, Boolean> handler;
    private Session session;
    private MessageConsumer consumer;

    public CaptureSubscriber(BiConsumer<String, Boolean> handler) throws NamingException, JMSException {
        this.handler = handler;
        ConnectionFactory factory =
                JndiResources.lookup(JndiResources.CONNECTION_FACTORY, ConnectionFactory.class);
        this.topic = JndiResources.lookup(JndiResources.TOPIC_CAPTURES, Topic.class);
        this.connection = factory.createConnection();
        this.connection.start();
    }

    /**
     * (Re)demarre l'abonnement avec un selecteur JMS (null = tout recevoir).
     * Une Session JMS n'est pas thread-safe : on en cree une nouvelle a chaque changement
     * de filtre au lieu de modifier celle qui livre deja des messages.
     */
    public synchronized void subscribe(String selector) throws JMSException {
        if (session != null) {
            session.close(); // ferme aussi l'ancien consumer
        }
        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        consumer = session.createConsumer(topic, selector);
        consumer.setMessageListener(this::onMessage);
    }

    private void onMessage(Message message) {
        try {
            if (message instanceof TextMessage) {
                handler.accept(((TextMessage) message).getText(), message.getBooleanProperty("rare"));
            }
        } catch (JMSException e) {
            System.err.println("[JMS] message illisible : " + e.getMessage());
        }
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (JMSException e) {
            System.err.println("[JMS] erreur a la fermeture : " + e.getMessage());
        }
    }
}
