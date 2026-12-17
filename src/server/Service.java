package server;

import common.Models.Booking;
import common.Models.Slot;
import common.Models.User;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import static server.Database.*;

/**
 * Logjika e biznesit. SINKRONIZIMI: të gjitha metodat që ndryshojnë rezervimet/terminët janë 'synchronized'
 * (një monitor), kështu që kontrolli dhe ndryshimi ndodhin si një e tërë: dy klientë nuk mund ta rezervojnë
 * të njëjtin termin. Mbrojtje shtesë: indeksi unik 'one_active_booking' në databazë.
 */
public class Service {
    static final int MAX_ACTIVE = 3;     // maksimumi i rezervimeve aktive për student
    static final int CANCEL_HOURS = 2;   // anulim/ndryshim deri 2 orë para terminit
    private static final String ACTIVE = "('PENDING','CONFIRMED')";

    /** Versioni i kalendarit: rritet pas çdo ndryshimi (publikim, fshirje, rezervim, anulim, ndryshim, vendim).
     *  Klientët e pyesin çdo 3 sekonda dhe rifreskojnë kalendarin kur ndryshon, që të gjithë ta shohin menjëherë. */
    private final AtomicLong version = new AtomicLong();

    public long version() { return version.get(); }

    // ---------- ndihmëse ----------
    private static int num(Object o) { return ((Number) o).intValue(); }
    private static LocalDateTime time(Object o) { return LocalDateTime.parse((String) o); }
    private static String now() { return LocalDateTime.now().toString(); }
    private static int count(String sql, Object... a) throws SQLException { return num(query(sql, a).get(0)[0]); }
    private static boolean isBooked(int slotId) throws SQLException {
        return count("SELECT COUNT(*) FROM bookings WHERE slot_id=? AND status IN " + ACTIVE, slotId) > 0;
    }

    public void audit(int userId, String action, String details) {
        try {
            update("INSERT INTO audit_log(user_id,action,details,timestamp) VALUES(?,?,?,?)", userId, action, details, now());
        } catch (SQLException e) { System.out.println("Audit dështoi: " + e.getMessage()); }
    }

    private void notifyUser(int userId, String message) {
        try {
            update("INSERT INTO notifications(user_id,message,created_at) VALUES(?,?,?)", userId, message, now());
        } catch (SQLException e) { System.out.println("Njoftimi dështoi: " + e.getMessage()); }
    }

    // ---------- hyrja ----------
    public User login(String username, String password) throws SQLException {
        List<Object[]> r = query("SELECT id, full_name, role FROM users WHERE username=? AND password_hash=?",
                username, hash(username, password));
        if (r.isEmpty()) {
            audit(0, "LOGIN_FAILED", username);
            throw new BusinessException("Përdoruesi ose fjalëkalimi është i gabuar.");
        }
        User u = new User(num(r.get(0)[0]), (String) r.get(0)[1], (String) r.get(0)[2]);
        audit(u.id(), "LOGIN", username);
        return u;
    }

    // ---------- terminët (kalendari) ----------
    /** Terminët e ardhshëm; professorId = null për të gjithë profesorët. */
    public List<Slot> slots(Integer professorId) throws SQLException {
        String sql = "SELECT s.id, s.professor_id, u.full_name, s.start_time, s.end_time, "
                + "EXISTS(SELECT 1 FROM bookings b WHERE b.slot_id=s.id AND b.status IN " + ACTIVE + ") "
                + "FROM slots s JOIN users u ON u.id=s.professor_id WHERE s.deleted=0 AND s.end_time>?";
        List<Object> args = new ArrayList<>();
        args.add(now());
        if (professorId != null) { sql += " AND s.professor_id=?"; args.add(professorId); }
        List<Slot> out = new ArrayList<>();
        for (Object[] r : query(sql + " ORDER BY s.start_time", args.toArray()))
            out.add(new Slot(num(r[0]), num(r[1]), (String) r[2], time(r[3]), time(r[4]), num(r[5]) == 1));
        return out;
    }

    public synchronized int publish(User prof, LocalDateTime start, int minutes) throws SQLException {
        start = start.truncatedTo(ChronoUnit.MINUTES);
        if (start.isBefore(LocalDateTime.now())) throw new BusinessException("Termini duhet të jetë në të ardhmen.");
        if (minutes < 10 || minutes > 120) throw new BusinessException("Kohëzgjatja duhet të jetë 10-120 minuta.");
        LocalDateTime end = start.plusMinutes(minutes);
        if (!query("SELECT 1 FROM slots WHERE professor_id=? AND deleted=0 AND start_time<? AND end_time>?",
                prof.id(), end.toString(), start.toString()).isEmpty())
            throw new BusinessException("Ky termin mbivendoset me një termin tjetër tuajin.");
        int id = insert("INSERT INTO slots(professor_id,start_time,end_time) VALUES(?,?,?)",
                prof.id(), start.toString(), end.toString());
        audit(prof.id(), "PUBLISH_SLOT", "slot=" + id + " " + start);
        version.incrementAndGet();
        return id;
    }

    public synchronized void deleteSlot(User prof, int slotId) throws SQLException {
        if (isBooked(slotId)) throw new BusinessException("Termini është i rezervuar, nuk mund të fshihet.");
        if (update("UPDATE slots SET deleted=1 WHERE id=? AND professor_id=? AND deleted=0", slotId, prof.id()) == 0)
            throw new BusinessException("Termini nuk ekziston ose nuk është i juaji.");
        audit(prof.id(), "DELETE_SLOT", "slot=" + slotId);
        version.incrementAndGet();
    }

    // ---------- rezervimet ----------
    public synchronized int book(User student, int slotId) throws SQLException {
        List<Object[]> s = query("SELECT professor_id, start_time FROM slots WHERE id=? AND deleted=0", slotId);
        if (s.isEmpty()) throw new BusinessException("Termini nuk ekziston.");
        if (time(s.get(0)[1]).isBefore(LocalDateTime.now())) throw new BusinessException("Termini ka kaluar.");
        if (isBooked(slotId)) throw new BusinessException("Termini është i zënë.");
        int active = count("SELECT COUNT(*) FROM bookings b JOIN slots s ON s.id=b.slot_id "
                + "WHERE b.student_id=? AND b.status IN " + ACTIVE + " AND s.start_time>?", student.id(), now());
        if (active >= MAX_ACTIVE)
            throw new BusinessException("Keni arritur kufirin e " + MAX_ACTIVE + " rezervimeve aktive.");
        int id = insert("INSERT INTO bookings(slot_id,student_id,status,created_at) VALUES(?,?,'PENDING',?)",
                slotId, student.id(), now());
        audit(student.id(), "BOOK", "slot=" + slotId + " booking=" + id);
        version.incrementAndGet();
        notifyUser(num(s.get(0)[0]), student.name() + " kërkoi rezervim për terminin #" + slotId + ".");
        return id;
    }

    /** Rreshti i rezervimit: [0]=student_id [1]=professor_id [2]=start [3]=status. */
    private Object[] booking(int id) throws SQLException {
        List<Object[]> r = query("SELECT b.student_id, s.professor_id, s.start_time, b.status FROM bookings b "
                + "JOIN slots s ON s.id=b.slot_id WHERE b.id=?", id);
        if (r.isEmpty()) throw new BusinessException("Rezervimi nuk ekziston.");
        return r.get(0);
    }

    private void checkActive(Object[] b) {
        if (!b[3].equals("PENDING") && !b[3].equals("CONFIRMED")) throw new BusinessException("Rezervimi nuk është aktiv.");
    }

    private void checkDeadline(Object[] b) {
        if (Duration.between(LocalDateTime.now(), time(b[2])).toHours() < CANCEL_HOURS)
            throw new BusinessException("Lejohet deri " + CANCEL_HOURS + " orë para terminit.");
    }

    public synchronized void cancel(User u, int bookingId) throws SQLException {
        Object[] b = booking(bookingId);
        boolean isStudent = u.role().equals("STUDENT") && u.id() == num(b[0]);
        boolean isProf = u.role().equals("PROFESSOR") && u.id() == num(b[1]);
        if (!isStudent && !isProf) throw new BusinessException("Nuk keni të drejtë ta anuloni këtë rezervim.");
        checkActive(b);
        if (isStudent) checkDeadline(b);   // profesori mund të anulojë kurdo
        update("UPDATE bookings SET status='CANCELLED' WHERE id=?", bookingId);
        audit(u.id(), "CANCEL_BOOKING", "booking=" + bookingId);
        version.incrementAndGet();
        notifyUser(isStudent ? num(b[1]) : num(b[0]), u.name() + " anuloi rezervimin #" + bookingId + ".");
    }

    /** Ndryshim = zhvendosja e rezervimit në një termin tjetër të lirë (kthehet në PENDING). */
    public synchronized void change(User student, int bookingId, int newSlotId) throws SQLException {
        Object[] b = booking(bookingId);
        if (num(b[0]) != student.id()) throw new BusinessException("Rezervimi nuk është i juaji.");
        checkActive(b);
        checkDeadline(b);
        List<Object[]> n = query("SELECT professor_id, start_time FROM slots WHERE id=? AND deleted=0", newSlotId);
        if (n.isEmpty()) throw new BusinessException("Termini i ri nuk ekziston.");
        if (time(n.get(0)[1]).isBefore(LocalDateTime.now())) throw new BusinessException("Termini i ri ka kaluar.");
        if (isBooked(newSlotId)) throw new BusinessException("Termini i ri është i zënë.");
        update("UPDATE bookings SET slot_id=?, status='PENDING' WHERE id=?", newSlotId, bookingId);
        audit(student.id(), "CHANGE_BOOKING", "booking=" + bookingId + " -> slot=" + newSlotId);
        version.incrementAndGet();
        notifyUser(num(b[1]), student.name() + " e lëshoi terminin e vjetër (rezervimi #" + bookingId + ").");
        notifyUser(num(n.get(0)[0]), student.name() + " kërkoi rezervim për terminin #" + newSlotId + ".");
    }

    public synchronized void decide(User prof, int bookingId, boolean confirm) throws SQLException {
        Object[] b = booking(bookingId);
        if (num(b[1]) != prof.id()) throw new BusinessException("Ky rezervim nuk i takon terminit tuaj.");
        if (!b[3].equals("PENDING")) throw new BusinessException("Rezervimi është shqyrtuar tashmë.");
        update("UPDATE bookings SET status=? WHERE id=?", confirm ? "CONFIRMED" : "REJECTED", bookingId);
        audit(prof.id(), confirm ? "CONFIRM_BOOKING" : "REJECT_BOOKING", "booking=" + bookingId);
        version.incrementAndGet();
        notifyUser(num(b[0]), prof.name() + (confirm ? " e konfirmoi" : " e refuzoi") + " rezervimin #" + bookingId + ".");
    }

    public List<Booking> bookings(User u) throws SQLException {
        String who = u.role().equals("STUDENT") ? "b.student_id" : "s.professor_id";
        List<Booking> out = new ArrayList<>();
        for (Object[] r : query("SELECT b.id, b.slot_id, st.full_name, pr.full_name, s.start_time, b.status "
                + "FROM bookings b JOIN slots s ON s.id=b.slot_id JOIN users st ON st.id=b.student_id "
                + "JOIN users pr ON pr.id=s.professor_id WHERE " + who + "=? ORDER BY s.start_time DESC", u.id()))
            out.add(new Booking(num(r[0]), num(r[1]), (String) r[2], (String) r[3], time(r[4]), (String) r[5]));
        return out;
    }

    // ---------- njoftime, raporte, evidencë ----------
    /** Njoftimet e palexuara (shënohen si të lexuara). Klienti e pyet serverin çdo disa sekonda. */
    public List<String> news(User u) throws SQLException {
        List<String> out = new ArrayList<>();
        for (Object[] r : query("SELECT id, message FROM notifications WHERE user_id=? AND is_read=0 ORDER BY id", u.id())) {
            out.add((String) r[1]);
            update("UPDATE notifications SET is_read=1 WHERE id=?", r[0]);
        }
        return out;
    }

    public String report(User prof) throws SQLException {
        int id = prof.id();
        String bk = "SELECT COUNT(*) FROM bookings b JOIN slots s ON s.id=b.slot_id WHERE s.professor_id=? AND b.status=?";
        return "Terminë të publikuar: " + count("SELECT COUNT(*) FROM slots WHERE professor_id=? AND deleted=0", id)
                + "\nTerminë të lirë (të ardhshëm): " + count("SELECT COUNT(*) FROM slots s WHERE s.professor_id=? AND s.deleted=0 "
                + "AND s.end_time>? AND NOT EXISTS(SELECT 1 FROM bookings b WHERE b.slot_id=s.id AND b.status IN " + ACTIVE + ")", id, now())
                + "\nRezervime në pritje: " + count(bk, id, "PENDING")
                + "\nRezervime të konfirmuara: " + count(bk, id, "CONFIRMED")
                + "\nRezervime të anuluara: " + count(bk, id, "CANCELLED")
                + "\nRezervime të refuzuara: " + count(bk, id, "REJECTED");
    }

    public List<String> auditLog(User u) throws SQLException {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss");
        List<String> out = new ArrayList<>();
        for (Object[] r : query("SELECT timestamp, action, details FROM audit_log WHERE user_id=? ORDER BY id DESC LIMIT 30", u.id()))
            out.add(time(r[0]).format(f) + "  " + r[1] + "  " + r[2]);
        return out;
    }
}
