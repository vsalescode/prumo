package dev.prumo.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import dev.prumo.alert.AlertsUnavailableException;
import dev.prumo.check.InvalidPackageListException;
import dev.prumo.manifest.InvalidManifestException;
import dev.prumo.release.ReleasesUnavailableException;

/** Erros no formato RFC 9457 (application/problem+json). */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(InvalidManifestException.class)
    ProblemDetail handleInvalidManifest(InvalidManifestException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Manifesto inválido");
        return problem;
    }

    @ExceptionHandler(InvalidPackageListException.class)
    ProblemDetail handleInvalidPackageList(InvalidPackageListException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Lista de pacotes inválida");
        return problem;
    }

    @ExceptionHandler(AlertsUnavailableException.class)
    ResponseEntity<ProblemDetail> handleAlertsUnavailable(AlertsUnavailableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        problem.setTitle("Alertas indisponíveis");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "30")
                .body(problem);
    }

    @ExceptionHandler(ReleasesUnavailableException.class)
    ResponseEntity<ProblemDetail> handleReleasesUnavailable(ReleasesUnavailableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        problem.setTitle("Versões indisponíveis");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "30")
                .body(problem);
    }
}
