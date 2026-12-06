package com.drina.jms;

import com.drina.model.Capture;
import com.drina.model.Owner;
import com.drina.server.CaptureListener;
import com.drina.server.OwnerRepository;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.DeliveryMode;
import javax.jms.JMSException;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.naming.NamingException;

/**
 * Publisher JMS : a chaque capture recue par le serveur, publie un message sur le Topic "captures".
 * Le message porte le proprietaire de la drina (ownerId) : les abonnes peuvent filtrer.
 */
public class CapturePublisher implements CaptureListener, AutoCloseable {

    private final OwnerRepository registre;
    private final Connection connection;
    private final Session session;
    private final MessageProducer producer;

    public CapturePublisher(OwnerRepository registre) throws NamingException, JMSException {
        this.registre = registre;

        // 1. JNDI : on recupere les ressources par leur nom logique
        ConnectionFactory factory =
                JndiResources.lookup(JndiResources.CONNECTION_FACTORY, ConnectionFactory.class);
        Topic topic = JndiResources.lookup(JndiResources.TOPIC_CAPTURES, Topic.class);

        // 2. JMS : connexion -> session -> producer
        connection = factory.createConnection();
        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        producer = session.createProducer(topic);
        producer.setDeliveryMode(DeliveryMode.NON_PERSISTENT);
        connection.start();
        System.out.println("[JMS] publisher pret sur le topic 'captures'");
    }

    /** synchronized : une Session JMS n'est pas thread-safe. */
    @Override
    public synchronized void onCapture(Capture capture) {
        try {
            Owner owner = registre.proprietaireDe(capture.getDrinaId());
            TextMessage message = session.createTextMessage(capture.toNotification());
            // Proprietes : permettent aux abonnes de FILTRER (selecteurs JMS) ou de reconstruire la capture
            message.setIntProperty("ownerId", owner == null ? -1 : owner.getId());
            message.setIntProperty("drinaId", capture.getDrinaId());
            message.setStringProperty("espece", capture.getEspece().name());
            message.setIntProperty("poidsGrammes", capture.getPoidsGrammes());
            message.setLongProperty("timestamp", capture.getTimestamp());
            message.setBooleanProperty("rare", capture.getEspece().isRare());
            producer.send(message);
        } catch (JMSException e) {
            System.err.println("[JMS] echec d'envoi : " + e.getMessage());
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (JMSException e) {
            System.err.println("[JMS] erreur a la fermeture : " + e.getMessage());
        }
    }
}
