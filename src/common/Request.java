package common;

import java.io.Serializable;

/** Kërkesa nga klienti: emri i veprimit + argumentet, p.sh. new Request("BOOK", slotId). */
public record Request(String action, Object... args) implements Serializable {
    public static final int PORT = 5000;   // porti i serverit
}
