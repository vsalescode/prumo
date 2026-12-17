package dev.prumo.web;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/**
 * CORS para o front, que em produção fica em outro domínio.
 *
 * <p>É um filtro, e não a configuração de CORS do Spring MVC, porque precisa rodar antes do
 * {@link AnalysisRateLimitFilter}: o 429 sai desse filtro sem passar pelo MVC, e sem os cabeçalhos de CORS o
 * navegador esconde a resposta e o front vê só um erro de rede. O {@code Retry-After} fica exposto para o
 * front conseguir dizer quanto esperar.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@EnableConfigurationProperties(CorsProperties.class)
public class ApiCorsFilter extends CorsFilter {

    public ApiCorsFilter(CorsProperties properties) {
        super(source(properties.allowedOrigins()));
    }

    private static UrlBasedCorsConfigurationSource source(List<String> allowedOrigins) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (allowedOrigins.isEmpty()) {
            return source;
        }
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST"));
        config.setAllowedHeaders(List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT));
        config.setExposedHeaders(List.of(HttpHeaders.RETRY_AFTER));
        config.setMaxAge(Duration.ofHours(1));
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
