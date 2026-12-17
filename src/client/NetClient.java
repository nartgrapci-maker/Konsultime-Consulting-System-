package client;

import common.Request;
import common.Response;

import java.io.*;
import java.net.Socket;

/** Lidhja TCP e klientit me serverin (pa JavaFX; përdoret edhe nga testet). */
public class NetClient implements AutoCloseable {
    private final Socket socket;
    private final ObjectOutputStream out;
    private final ObjectInputStream in;

    public NetClient(String host) throws IOException {
        socket = new Socket(host, Request.PORT);
        socket.setSoTimeout(10000);   // nëse serveri nuk përgjigjet në 10 s -> gabim, jo ngrirje
        out = new ObjectOutputStream(socket.getOutputStream());
        out.flush();
        in = new ObjectInputStream(socket.getInputStream());
    }

    /** Dërgon një kërkesë dhe pret përgjigjen (synchronized: një kërkesë në çast për këtë lidhje). */
    public synchronized Response call(String action, Object... args) throws IOException {
        out.writeObject(new Request(action, args));
        out.reset();
        out.flush();
        try {
            return (Response) in.readObject();
        } catch (ClassNotFoundException e) {
            throw new IOException("Përgjigje e pavlefshme", e);
        }
    }

    @Override
    public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
