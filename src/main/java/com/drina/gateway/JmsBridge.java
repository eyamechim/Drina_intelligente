package com.drina.gateway;

import com.drina.jms.JndiResources;
import com.drina.model.Capture;
import com.drina.model.Espece;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.JMSException;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.MessageListener;
import javax.jms.Session;
import javax.jms.Topic;
import javax.naming.NamingException;

/**
 * Pont JMS -> TCP : la passerelle est un ABONNE du Topic "captures" comme les autres.
 * Elle recoit chaque capture et la pousse aux telephones du bon proprietaire.
 */
public class JmsBridge implements MessageListener, AutoCloseable {

    private final TcpGateway passerelle;
    private final Connection connection;

    public JmsBridge(TcpGateway passerelle) throws NamingException, JMSException {
        this.passerelle = passerelle;
        ConnectionFactory factory =
                JndiResources.lookup(JndiResources.CONNECTION_FACTORY, ConnectionFactory.class);
        Topic topic = JndiResources.lookup(JndiResources.TOPIC_CAPTURES, Topic.class);
        connection = factory.createConnection();
        Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        MessageConsumer consumer = session.createConsumer(topic);
        consumer.setMessageListener(this);
        connection.start();
        System.out.println("[Pont JMS] la passerelle est abonnee au topic 'captures'");
    }

    @Override
    public void onMessage(Message message) {
        try {
            int ownerId = message.getIntProperty("ownerId");
            Capture capture = new Capture(
                    message.getIntProperty("drinaId"),
                    Espece.valueOf(message.getStringProperty("espece")),
                    message.getIntProperty("poidsGrammes"),
                    message.getLongProperty("timestamp"));
            passerelle.diffuserCapture(ownerId, capture);
        } catch (JMSException | IllegalArgumentException e) {
            System.err.println("[Pont JMS] message ignore : " + e.getMessage());
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (JMSException e) {
            System.err.println("[Pont JMS] erreur a la fermeture : " + e.getMessage());
        }
    }
}
