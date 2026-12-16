package dev.prumo.manifest;

/** O manifesto enviado está vazio, malformado ou não é do tipo informado. */
public class InvalidManifestException extends RuntimeException {

    public InvalidManifestException(String message) {
        super(message);
    }

    public InvalidManifestException(String message, Throwable cause) {
        super(message, cause);
    }
}
