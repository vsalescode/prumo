package dev.prumo.alert;

/** A aba ainda não tem cópia para servir: a primeira atualização não terminou ou não deu certo. */
public class AlertsUnavailableException extends RuntimeException {

    public AlertsUnavailableException(String message) {
        super(message);
    }
}
