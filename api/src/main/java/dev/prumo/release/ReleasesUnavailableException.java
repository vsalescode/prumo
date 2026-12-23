package dev.prumo.release;

/** O painel ainda não tem cópia para servir: a primeira atualização não terminou ou não deu certo. */
public class ReleasesUnavailableException extends RuntimeException {

    public ReleasesUnavailableException(String message) {
        super(message);
    }
}
