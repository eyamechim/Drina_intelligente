package com.drina.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Client de TEST en console (simule le telephone) : se connecte, liste les drinas,
 * puis affiche tout ce que la passerelle pousse.
 * Usage : GatewayTestClient [hote] [email] [motDePasse]
 */
public class GatewayTestClient {

    public static void main(String[] args) throws Exception {
        String hote = args.length > 0 ? args[0] : "localhost";
        String email = args.length > 1 ? args[1] : "ali@drina.tn";
        String motDePasse = args.length > 2 ? args[2] : "ali123";
        ObjectMapper mapper = new ObjectMapper();

        try (Socket socket = new Socket(hote, TcpGateway.PORT)) {
            PrintWriter out = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            ObjectNode login = mapper.createObjectNode();
            login.put("cmd", "login");
            login.put("email", email);
            login.put("password", motDePasse);
            out.println(login);

            ObjectNode drinas = mapper.createObjectNode();
            drinas.put("cmd", "drinas");
            out.println(drinas);

            String ligne;
            while ((ligne = in.readLine()) != null) {
                System.out.println("<- " + ligne);
            }
        }
    }
}
