package dev.prumo.web;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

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
import org.springframework.web.util.UrlPathHelper;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import tools.jackson.databind.json.JsonMapper;

/**
 * Limita quantas análises e verificações de pacotes cada IP pode pedir. Só vale para {@code POST /api/v1/analyses}
 * e {@code POST /api/v1/package-checks}, as rotas que chamam os serviços externos; a leitura do manifesto e o resto
 * da API ficam livres.
 *
 * <p>Cada IP tem um balde (token bucket) por rota, com cota própria, que enche aos poucos. Os baldes ficam num
 * cache com tamanho máximo e somem depois de uma janela sem uso, então a memória tem teto mesmo com muitos IPs
 * diferentes. O IP vem
 * de {@code getRemoteAddr()}, que já considera o proxy reverso ({@code server.forward-headers-strategy}).
 */
@Component
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitFilter extends OncePerRequestFilter {

    static final String ANALYSES = "/api/v1/analyses";
    static final String PACKAGE_CHECKS = "/api/v1/package-checks";

    /** Rota limitada, com a cota e as palavras da mensagem de 429. */
    private record LimitedRoute(int perWindow, String plural, String title) {
    }

    private final Map<String, LimitedRoute> routes;

    private final RateLimitProperties properties;
    private final Cache<String, Bucket> buckets;
    private final JsonMapper json = JsonMapper.builder().build();

    public RateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
        this.routes = Map.of(
                ANALYSES, new LimitedRoute(properties.analysesPerWindow(), "análises", "Muitas análises seguidas"),
                PACKAGE_CHECKS, new LimitedRoute(properties.checksPerWindow(), "verificações",
                        "Muitas verificações seguidas"));
        this.buckets = Caffeine.newBuilder()
                .maximumSize(properties.maxTrackedClients())
                .expireAfterAccess(properties.window())
                .build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !(HttpMethod.POST.matches(request.getMethod()) && routes.containsKey(path(request)));
    }

    /**
     * Caminho como o MVC o casa com a rota: sem o conteúdo depois de {@code ;}, sem barras duplicadas e decodificado.
     * Com o {@code getRequestURI()} cru, {@code /api/v1/package-checks;x=1} chegaria ao controller sem passar pelo
     * limite.
     */
    private static String path(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getLookupPathForRequest(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = path(request);
        LimitedRoute route = routes.get(path);
        Bucket bucket = buckets.get(request.getRemoteAddr() + " " + path,
                key -> newBucket(route.perWindow()));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            chain.doFilter(request, response);
            return;
        }
        long waitSeconds = Math.max(1, Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                "Limite de " + route.perWindow() + " " + route.plural() + " a cada " + windowText()
                        + ". Tente de novo em " + waitSeconds + " s.");
        problem.setTitle(route.title());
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

    private Bucket newBucket(int perWindow) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(perWindow)
                        .refillGreedy(perWindow, properties.window())
                        .build())
                .build();
    }
}
