package dev.prumo.version;

/** Distância entre a versão usada e a mais recente estável. */
public enum UpdateType {
    /** Já está na mais recente (ou à frente dela). */
    NONE,
    PATCH,
    MINOR,
    MAJOR,
    /** Não deu para comparar: versão ausente, intervalo sem limite inferior ou registro indisponível. */
    UNKNOWN;

    /** Classifica pela primeira parte numérica que muda entre {@code current} e {@code latest}. */
    static UpdateType between(int[] current, int[] latest) {
        if (latest[0] != current[0]) {
            return MAJOR;
        }
        if (latest[1] != current[1]) {
            return MINOR;
        }
        return PATCH;
    }
}
