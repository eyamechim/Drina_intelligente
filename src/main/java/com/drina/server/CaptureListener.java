package com.drina.server;

import com.drina.model.Capture;

/**
 * Point d'extension : le recepteur UDP previent ses listeners a chaque capture.
 * Marhla 2 : un listener publiera sur JMS. Marhla 3 : un autre stockera l'historique pour RMI.
 */
public interface CaptureListener {
    void onCapture(Capture capture);
}
