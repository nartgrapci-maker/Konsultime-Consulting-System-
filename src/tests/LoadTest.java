package tests;

import client.NetClient;
import common.Response;

import java.io.ObjectOutputStream;
import java.net.Socket;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Testet e kërkuara nga projekti (serveri duhet të jetë i ndezur):
 *  1) 3 klientë njëkohësisht  2) 10 kërkesa paralele për të njëjtin termin  3) shkëputje/gabim/veprim i paautorizuar
 *  4) skenari normal + rregullat.
 */
public class LoadTest {
    static int passed = 0, failed = 0;
    static String host = "localhost";

    public static void main(String[] args) throws Exception {
        if (args.length > 0) host = args[0];
        System.out.println("=== TEST 1: tre klientë të pavarur njëkohësisht ===");  test1();
        System.out.println("\n=== TEST 2: 10 kërkesa paralele për të njëjtin termin ==="); test2();
        System.out.println("\n=== TEST 3: shkëputje, kërkesë e pavlefshme, veprim i paautorizuar ==="); test3();
        System.out.println("\n=== TEST 4: skenari normal, njoftimet dhe rregullat ==="); test4();
        System.out.println("\nREZULTATI: " + passed + " kaluan, " + failed + " dështuan.");
        System.exit(failed == 0 ? 0 : 1);
    }

    static void check(String name, boolean ok) {
        System.out.println((ok ? "  [OK]      " : "  [DËSHTOI] ") + name);
        if (ok) passed++; else failed++;
    }

    static NetClient login(String u, String p) throws Exception {
        NetClient c = new NetClient(host);
        Response r = c.call("LOGIN", u, p);
        if (!r.ok()) throw new IllegalStateException("Login dështoi: " + u + " " + r.message());
        return c;
    }

    /** Publikon një termin larg në të ardhmen dhe kthen ID-në. */
    static int publish(NetClient prof) throws Exception {
        Random rnd = new Random();
        for (int i = 0; i < 30; i++) {
            LocalDateTime t = LocalDateTime.now().plusDays(400 + rnd.nextInt(5000)).withHour(8 + rnd.nextInt(10)).withMinute(0);
            Response r = prof.call("PUBLISH", t, 30);
            if (r.ok()) return (Integer) r.data();
        }
        throw new IllegalStateException("Nuk u publikua termin");
    }

    static void test1() throws Exception {
        try (NetClient prof = login("prof1", "prof123"); NetClient s1 = login("stud1", "stud123"); NetClient s2 = login("stud2", "stud123")) {
            check("3 klientë të kyçur njëkohësisht", true);
            ExecutorService ex = Executors.newFixedThreadPool(3);
            Future<Response> a = ex.submit(() -> prof.call("BOOKINGS"));
            Future<Response> b = ex.submit(() -> s1.call("SLOTS"));
            Future<Response> c = ex.submit(() -> s2.call("BOOKINGS"));
            check("kërkesat e 3 klientëve kryhen paralelisht dhe kthejnë OK", a.get().ok() && b.get().ok() && c.get().ok());
            ex.shutdown();
        }
    }

    static void test2() throws Exception {
        int n = 10;
        NetClient prof = login("prof1", "prof123");
        int slot = publish(prof);
        System.out.println("  Termini i publikuar: #" + slot);
        List<NetClient> students = new ArrayList<>();
        for (int i = 1; i <= n; i++) students.add(login("stud" + i, "stud123"));

        CountDownLatch ready = new CountDownLatch(n), go = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger(), losses = new AtomicInteger();
        Map<Integer, Integer> won = new ConcurrentHashMap<>();
        ExecutorService ex = Executors.newFixedThreadPool(n);
        for (int i = 0; i < n; i++) {
            int idx = i;
            ex.submit(() -> {
                try {
                    ready.countDown(); go.await();   // të gjithë nisin në të njëjtin çast
                    Response r = students.get(idx).call("BOOK", slot);
                    if (r.ok()) { wins.incrementAndGet(); won.put(idx, (Integer) r.data()); } else losses.incrementAndGet();
                } catch (Exception e) { e.printStackTrace(); }
                return null;
            });
        }
        ready.await();
        go.countDown();
        ex.shutdown();
        ex.awaitTermination(30, TimeUnit.SECONDS);

        System.out.println("  Fituan: " + wins + ", humbën: " + losses);
        check("saktësisht 1 rezervim i pranuar nga " + n + " kërkesa të njëkohshme", wins.get() == 1);
        check("të tjerat " + (n - 1) + " u refuzuan (termini i zënë)", losses.get() == n - 1);
        for (var e : won.entrySet()) check("fituesi e anulon rezervimin", students.get(e.getKey()).call("CANCEL", e.getValue()).ok());
        check("profesori e fshin terminin", prof.call("DELETE", slot).ok());
        students.forEach(NetClient::close);
        prof.close();
    }

    static void test3() throws Exception {
        login("stud3", "stud123").close();
        check("klienti shkëputet papritur (pa mbyllje të rregullt)", true);

        try (Socket raw = new Socket(host, common.Request.PORT)) {
            raw.getOutputStream().write(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10});
        }
        check("dërgohen bajte të pavlefshme në soket", true);

        try (Socket raw = new Socket(host, common.Request.PORT)) {
            ObjectOutputStream o = new ObjectOutputStream(raw.getOutputStream());
            o.writeObject("kjo nuk është Request");
            o.flush();
        }
        check("dërgohet objekt i gabuar (String në vend të Request)", true);

        try (NetClient c = new NetClient(host)) { check("serveri përgjigjet PONG pas gabimeve", c.call("PING").ok()); }

        try (NetClient c = new NetClient(host)) {
            check("veprim pa u kyçur refuzohet", !c.call("BOOKINGS").ok());
            check("login me fjalëkalim të gabuar refuzohet", !c.call("LOGIN", "stud5", "gabim").ok());
        }
        try (NetClient s = login("stud4", "stud123")) {
            check("studenti nuk mund të publikojë termin (autorizim)", !s.call("PUBLISH", LocalDateTime.now().plusDays(5000), 30).ok());
            check("studenti nuk mund të shohë raportin e profesorit", !s.call("REPORT").ok());
            check("kërkesë pa parametra refuzohet pa e rrëzuar serverin", !s.call("BOOK").ok());
            check("veprim i panjohur refuzohet", !s.call("FSHI_GJITHÇKA").ok());
        }
        try (NetClient p = login("prof1", "prof123")) {
            check("profesori nuk mund të rezervojë (autorizim)", !p.call("BOOK", 1).ok());
        }
        try (NetClient c = new NetClient(host)) { check("serveri ende funksionon në fund", c.call("PING").ok()); }
    }

    @SuppressWarnings("unchecked")
    static void test4() throws Exception {
        try (NetClient prof = login("prof2", "prof123"); NetClient stud = login("stud6", "stud123"); NetClient stud2 = login("stud7", "stud123")) {
            int a = publish(prof), b = publish(prof);
            check("profesori publikon 2 terminë (#" + a + ", #" + b + ")", a > 0 && b > 0);
            Response r = stud.call("BOOK", a);
            check("studenti rezervon terminin #" + a, r.ok());
            int booking = (Integer) r.data();
            check("termini i rezervuar shfaqet si i zënë te studentët e tjerë", !stud2.call("BOOK", a).ok());
            check("profesori merr njoftim për rezervimin", !((List<String>) prof.call("NEWS").data()).isEmpty());
            check("njoftimi lexohet vetëm një herë", ((List<String>) prof.call("NEWS").data()).isEmpty());
            check("profesori e konfirmon rezervimin", prof.call("CONFIRM", booking).ok());
            check("studenti merr njoftim për konfirmimin", !((List<String>) stud.call("NEWS").data()).isEmpty());
            check("konfirmimi i përsëritur refuzohet", !prof.call("CONFIRM", booking).ok());
            check("studenti e ndryshon rezervimin (zhvendos në #" + b + ")", stud.call("CHANGE", booking, b).ok());
            check("ndryshimi te termin i zënë refuzohet", !stud2.call("CHANGE", booking, b).ok());
            check("profesori nuk e fshin terminin e rezervuar", !prof.call("DELETE", b).ok());
            check("profesori e refuzon rezervimin e ri", prof.call("REJECT", booking).ok());
            check("termini bëhet sërish i lirë dhe fshihet", prof.call("DELETE", b).ok() && prof.call("DELETE", a).ok());

            // rregulli: maksimumi 3 rezervime aktive
            int[] ids = new int[4];
            for (int i = 0; i < 4; i++) ids[i] = publish(prof);
            int[] bookings = new int[3];
            boolean first3 = true;
            for (int i = 0; i < 3; i++) { Response x = stud2.call("BOOK", ids[i]); first3 &= x.ok(); if (x.ok()) bookings[i] = (Integer) x.data(); }
            check("studenti rezervon 3 terminë", first3);
            check("rezervimi i 4-të refuzohet (maksimumi 3 aktive)", !stud2.call("BOOK", ids[3]).ok());
            for (int i = 0; i < 3; i++) stud2.call("CANCEL", bookings[i]);
            for (int id : ids) prof.call("DELETE", id);

            check("raporti i profesorit", prof.call("REPORT").ok());
            Response log = prof.call("AUDIT");
            check("evidenca (audit) ka shënime", log.ok() && !((List<String>) log.data()).isEmpty());
        }
    }
}
