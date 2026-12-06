package com.drina.jms;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;

/**
 * Acces JNDI centralise : lookup des ressources JMS declarees dans jndi.properties.
 */
public final class JndiResources {

    public static final String CONNECTION_FACTORY = "ConnectionFactory";
    public static final String TOPIC_CAPTURES = "captures";

    private JndiResources() { }

    public static <T> T lookup(String name, Class<T> type) throws NamingException {
        Context ctx = new InitialContext(); // lit jndi.properties dans le classpath
        try {
            return type.cast(ctx.lookup(name));
        } finally {
            ctx.close();
        }
    }
}
