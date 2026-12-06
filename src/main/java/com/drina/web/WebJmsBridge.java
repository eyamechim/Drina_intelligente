package com.drina.web;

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
import java.util.function.BiConsumer;

/**
 * Abonne JMS du site web : comme le JmsBridge d'origine (passerelle TCP), il s'abonne au Topic "captures"
 * (ressources trouvees par JNDI) mais transmet chaque capture au WebEventHub, qui la pousse aux navigateurs.
 */
public class WebJmsBridge implements MessageListener, AutoCloseable {

    private final BiConsumer<Integer, Capture> destinataire;
    private final Connection connection;

    public WebJmsBridge(BiConsumer<Integer, Capture> destinataire) throws NamingException, JMSException {
        this.destinataire = destinataire;
        ConnectionFactory factory = JndiResources.lookup(JndiResources.CONNECTION_FACTORY, ConnectionFactory.class);
        Topic topic = JndiResources.lookup(JndiResources.TOPIC_CAPTURES, Topic.class);
        connection = factory.createConnection();
        Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        MessageConsumer consumer = session.createConsumer(topic);
        consumer.setMessageListener(this);
        connection.start();
        System.out.println("[Pont JMS web] abonne au topic 'captures'");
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
            destinataire.accept(ownerId, capture);
        } catch (JMSException | IllegalArgumentException e) {
            System.err.println("[Pont JMS web] message ignore : " + e.getMessage());
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (JMSException e) {
            System.err.println("[Pont JMS web] erreur a la fermeture : " + e.getMessage());
        }
    }
}
