package server;

import common.Request;

import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Serveri (proces i veçantë): pranon lidhje dhe çdo klient e jep te një thread i ExecutorService. */
public class ServerMain {
    public static void main(String[] args) throws Exception {
        Database.init();
        Service service = new Service();
        ExecutorService pool = Executors.newFixedThreadPool(50);
        try (ServerSocket server = new ServerSocket(Request.PORT)) {
            System.out.println("Serveri po dëgjon në portin " + Request.PORT + " ...");
            while (true) {
                Socket client = server.accept();
                pool.execute(new ClientHandler(client, service));
            }
        }
    }
}
