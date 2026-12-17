package server;

import common.Models.User;
import common.Request;
import common.Response;

import java.io.*;
import java.net.Socket;
import java.time.LocalDateTime;

/** Shërben një klient (Runnable i ekzekutuar nga ExecutorService). Pas LOGIN, lidhja mban përdoruesin. */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final Service service;
    private User user;   // null derisa klienti të kyçet

    public ClientHandler(Socket socket, Service service) {
        this.socket = socket;
        this.service = service;
    }

    private void log(String msg) {
        System.out.println(Thread.currentThread().getName() + " | " + socket.getRemoteSocketAddress() + " | " + msg);
    }

    @Override
    public void run() {
        log("u lidh");
        try (socket;
             ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream())) {
            out.flush();
            socket.setSoTimeout(10 * 60 * 1000);   // 10 min pa aktivitet -> mbyllet
            ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
            while (true) {
                Object o = in.readObject();
                Response resp = o instanceof Request req ? handle(req) : Response.error("Mesazh i pavlefshëm.");
                out.writeObject(resp);
                out.reset();
                out.flush();
            }
        } catch (EOFException | java.net.SocketException e) {
            log("u shkëput");
        } catch (Exception e) {   // të dhëna të këqija, timeout etj. -> vetëm kjo lidhje mbyllet, serveri vazhdon
            log("lidhja u mbyll: " + e);
        }
    }

    private Response handle(Request req) {
        if (!"VERSION".equals(req.action())) log(req.action());   // VERSION vjen çdo 3 s, nuk e mbushim logun
        try {
            Object[] a = req.args();
            switch (req.action()) {
                case "PING": return Response.ok("PONG", null);
                case "LOGIN":
                    user = service.login((String) a[0], (String) a[1]);
                    return Response.ok("Mirësevini, " + user.name(), user);
            }
            if (user == null) return Response.error("Nuk jeni i kyçur.");
            switch (req.action()) {
                // për të gjithë përdoruesit
                case "SLOTS":    return Response.ok("OK", service.slots(a.length > 0 ? (Integer) a[0] : null));
                case "BOOKINGS": return Response.ok("OK", service.bookings(user));
                case "NEWS":     return Response.ok("OK", service.news(user));
                case "VERSION":  return Response.ok("OK", service.version());
                case "AUDIT":    return Response.ok("OK", service.auditLog(user));
                case "CANCEL":   service.cancel(user, (int) a[0]); return Response.ok("Rezervimi u anulua.", null);
                // vetëm studenti
                case "BOOK":     need("STUDENT"); return Response.ok("Rezervimi u krye, pret konfirmimin.", service.book(user, (int) a[0]));
                case "CHANGE":   need("STUDENT"); service.change(user, (int) a[0], (int) a[1]); return Response.ok("Rezervimi u zhvendos.", null);
                // vetëm profesori
                case "PUBLISH":  need("PROFESSOR"); return Response.ok("Termini u publikua.", service.publish(user, (LocalDateTime) a[0], (int) a[1]));
                case "DELETE":   need("PROFESSOR"); service.deleteSlot(user, (int) a[0]); return Response.ok("Termini u fshi.", null);
                case "CONFIRM":  need("PROFESSOR"); service.decide(user, (int) a[0], true); return Response.ok("Rezervimi u konfirmua.", null);
                case "REJECT":   need("PROFESSOR"); service.decide(user, (int) a[0], false); return Response.ok("Rezervimi u refuzua.", null);
                case "REPORT":   need("PROFESSOR"); return Response.ok("OK", service.report(user));
                default:         return Response.error("Veprim i panjohur.");
            }
        } catch (BusinessException e) {
            return Response.error(e.getMessage());
        } catch (ClassCastException | ArrayIndexOutOfBoundsException | NullPointerException e) {
            return Response.error("Kërkesë e pavlefshme (parametra të gabuar).");
        } catch (Exception e) {
            log("gabim i brendshëm: " + e);
            return Response.error("Gabim i brendshëm i serverit.");
        }
    }

    /** Autorizimi sipas rolit; përpjekjet e paautorizuara regjistrohen në audit. */
    private void need(String role) {
        if (!user.role().equals(role)) {
            service.audit(user.id(), "UNAUTHORIZED", "kërkoi veprim të rolit " + role);
            throw new BusinessException("Nuk keni autorizim për këtë veprim.");
        }
    }
}
