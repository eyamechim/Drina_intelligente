package com.drina.corba;

import org.glassfish.gmbal.ManagedObjectManager;
import org.glassfish.gmbal.ManagedObjectManagerFactory;
import org.glassfish.gmbal.ManagedObjectManagerService;

import javax.management.ObjectName;

/** Désactive les MBeans de diagnostic GMBAL de l'ORB sans désactiver CORBA/IIOP. */
public final class NoopManagedObjectManagerService implements ManagedObjectManagerService {

    @Override
    public ManagedObjectManager create(String domain) {
        return ManagedObjectManagerFactory.createNOOP();
    }

    @Override
    public ManagedObjectManager create(ObjectName parent) {
        return ManagedObjectManagerFactory.createNOOP();
    }
}
