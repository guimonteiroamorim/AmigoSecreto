package br.unitins.amigosecreto.exception;

public class ArmazenamentoIndisponivelException extends RuntimeException {
    public ArmazenamentoIndisponivelException(String message) {
        super(message);
    }

    public ArmazenamentoIndisponivelException(String message, Throwable cause) {
        super(message, cause);
    }
}
