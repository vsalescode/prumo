package dev.prumo.web;

import java.io.IOException;
import java.time.Duration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import tools.jackson.databind.json.JsonMapper;

/**
 * Limita quantas análises cada IP pode pedir. Só vale para {@code POST /api/v1/analyses}, que é a rota que
 * chama os serviços externos; a leitura do manifesto e o resto da API ficam livres.
 *
 * <p>Cada IP tem um balde (token bucket) que enche aos poucos. Os baldes ficam num cache com tamanho máximo
 * e somem depois de uma janela sem uso, então a memória tem teto mesmo com muitos IPs diferentes. O IP vem
 * de {@code getRemoteAddr()}, que já considera o proxy reverso ({@code server.forward-headers-strategy}).
 */
@Component
@EnableConfigurationProperties(RateLimitProperties.class)
public class AnalysisRateLimitFilter extends OncePerRequestFilter {

    static final String PATH = "/api/v1/analyses";

    private final RateLimitProperties properties;
    private final Cache<String, Bucket> buckets;
    private final JsonMapper json = JsonMapper.builder().build();

    public AnalysisRateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
        this.buckets = Caffeine.newBuilder()
                .maximumSize(properties.maxTrackedClients())
                .expireAfterAccess(properties.window())
                .build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !(HttpMethod.POST.matches(request.getMethod()) && PATH.equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Bucket bucket = buckets.get(request.getRemoteAddr(), ip -> newBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            chain.doFilter(request, response);
            return;
        }
        long waitSeconds = Math.max(1, Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                "Limite de " + properties.analysesPerWindow() + " análises a cada " + windowText()
                        + ". Tente de novo em " + waitSeconds + " s.");
        problem.setTitle("Muitas análises seguidas");
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(waitSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getWriter(), problem);
    }

    private String windowText() {
        long minutes = properties.window().toMinutes();
        if (minutes == 1) {
            return "minuto";
        }
        if (minutes > 1) {
            return minutes + " minutos";
        }
        long seconds = properties.window().toSeconds();
        return seconds == 1 ? "segundo" : seconds + " segundos";
    }

    private Bucket newBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(properties.analysesPerWindow())
                        .refillGreedy(properties.analysesPerWindow(), properties.window())
                        .build())
                .build();
    }
}
