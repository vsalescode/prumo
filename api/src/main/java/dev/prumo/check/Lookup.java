package dev.prumo.check;

/**
 * Resposta de um serviço externo, ou o registro de que ele não respondeu. Separa "não achou nada" de "não deu para
 * perguntar".
 *
 * @param value       a resposta, quando houve
 * @param unavailable nome de exibição do serviço que falhou, ou {@code null}
 */
record Lookup<T>(T value, String unavailable) {

    static <T> Lookup<T> ok(T value) {
        return new Lookup<>(value, null);
    }

    static <T> Lookup<T> failed(String service) {
        return new Lookup<>(null, service);
    }

    boolean failed() {
        return unavailable != null;
    }
}
