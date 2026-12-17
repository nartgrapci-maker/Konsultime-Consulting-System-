package server;

/** Gabim i rregullave (p.sh. "Termini është i zënë"). Mesazhi i shfaqet përdoruesit. */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) { super(message); }
}
