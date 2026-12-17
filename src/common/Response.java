package common;

import java.io.Serializable;

/** Përgjigja e serverit: sukses/gabim, mesazh dhe (opsionalisht) të dhëna. */
public record Response(boolean ok, String message, Object data) implements Serializable {
    public static Response ok(String message, Object data) { return new Response(true, message, data); }
    public static Response error(String message) { return new Response(false, message, null); }
}
