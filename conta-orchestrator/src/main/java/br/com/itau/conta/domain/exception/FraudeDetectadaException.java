package br.com.itau.conta.domain.exception;

public class FraudeDetectadaException extends RuntimeException {

    public FraudeDetectadaException(String message) {
        super(message);
    }
}
