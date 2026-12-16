package dev.prumo.integration;

/** Um serviço externo falhou, demorou demais ou está com o circuito aberto. */
public class ExternalServiceException extends RuntimeException {

    private final ExternalService service;

    public ExternalServiceException(ExternalService service, String message, Throwable cause) {
        super(service.displayName() + ": " + message, cause);
        this.service = service;
    }

    public ExternalService service() {
        return service;
    }
}
