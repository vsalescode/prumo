package dev.prumo.integration;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;

/**
 * Executa chamadas externas com retry e circuit breaker, um de cada por serviço.
 *
 * <p>Só falhas transitórias (rede, timeout, 5xx, 429) contam: elas são repetidas uma vez e entram na
 * taxa de falha do circuito. Com o circuito aberto, as chamadas falham na hora, sem esperar timeout,
 * e a análise segue sem aquele serviço.
 */
public class ResilientCaller {

    static final Predicate<Throwable> TRANSIENT = e -> e instanceof ResourceAccessException
            || e instanceof HttpServerErrorException
            || e instanceof HttpClientErrorException.TooManyRequests;

    private final Map<ExternalService, CircuitBreaker> breakers = new EnumMap<>(ExternalService.class);
    private final Map<ExternalService, Retry> retries = new EnumMap<>(ExternalService.class);

    public ResilientCaller(CircuitBreakerConfig breakerConfig, RetryConfig retryConfig) {
        for (ExternalService service : ExternalService.values()) {
            breakers.put(service, CircuitBreaker.of(service.name(), breakerConfig));
            retries.put(service, Retry.of(service.name(), retryConfig));
        }
    }

    public static ResilientCaller withDefaults() {
        return new ResilientCaller(defaultBreakerConfig(), defaultRetryConfig(Duration.ofMillis(300)));
    }

    public static CircuitBreakerConfig defaultBreakerConfig() {
        return CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(3)
                .recordException(TRANSIENT)
                .build();
    }

    public static RetryConfig defaultRetryConfig(Duration wait) {
        return RetryConfig.custom()
                .maxAttempts(2)
                .waitDuration(wait)
                .retryOnException(TRANSIENT)
                .build();
    }

    public <T> T call(ExternalService service, Supplier<T> call) {
        Supplier<T> decorated = Retry.decorateSupplier(retries.get(service),
                CircuitBreaker.decorateSupplier(breakers.get(service), call));
        try {
            return decorated.get();
        } catch (CallNotPermittedException e) {
            throw new ExternalServiceException(service, "fora do ar há pouco; consulta suspensa por alguns segundos", e);
        } catch (RuntimeException e) {
            throw new ExternalServiceException(service, e.getMessage(), e);
        }
    }

    public CircuitBreaker.State state(ExternalService service) {
        return breakers.get(service).getState();
    }
}
