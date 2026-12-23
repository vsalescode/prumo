package dev.prumo.check;

/** A lista de nomes pedida não pode ser verificada: vazia, grande demais, com nome inválido ou repetido. */
public class InvalidPackageListException extends IllegalArgumentException {

    public InvalidPackageListException(String message) {
        super(message);
    }
}
