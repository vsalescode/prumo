package dev.prumo.web;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param allowedOrigins origens do front que podem chamar a API pelo navegador (por exemplo
 *                       {@code https://prumo.exemplo.dev}); vazio desliga o CORS
 */
@ConfigurationProperties("prumo.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null
                ? List.of()
                : allowedOrigins.stream().map(String::strip).filter(origin -> !origin.isEmpty()).toList();
    }
}
