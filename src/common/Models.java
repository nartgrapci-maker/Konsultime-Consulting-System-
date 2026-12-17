package common;

import java.io.Serializable;
import java.time.LocalDateTime;

/** Objektet që shkëmbehen klient <-> server (Object Serialization). */
public final class Models {
    private Models() {}

    public record User(int id, String name, String role) implements Serializable {}

    public record Slot(int id, int professorId, String professor,
                       LocalDateTime start, LocalDateTime end, boolean booked) implements Serializable {}

    public record Booking(int id, int slotId, String student, String professor,
                          LocalDateTime start, String status) implements Serializable {}
}
