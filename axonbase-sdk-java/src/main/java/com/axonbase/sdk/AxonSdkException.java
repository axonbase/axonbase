package com.axonbase.sdk;

/** Erro do lado cliente/SDK do AxonBase. */
public class AxonSdkException extends RuntimeException {

    /** Outra transação confirmou antes sobre o que esta leu ou gravou: repita a transação inteira. */
    public static final int CONFLICT = -32009;

    private final int code;

    public AxonSdkException(String message, int code) {
        super(message);
        this.code = code;
    }

    public AxonSdkException(String message) {
        super(message);
        this.code = 0;
    }

    public AxonSdkException(String message, Throwable cause) {
        super(message, cause);
        this.code = 0;
    }

    /** O código do erro devolvido pelo servidor, ou zero quando a falha foi do próprio cliente. */
    public int code() {
        return code;
    }
}