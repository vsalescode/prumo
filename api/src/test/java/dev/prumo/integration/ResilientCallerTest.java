package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;

class ResilientCallerTest {

    @Test
    void circuitOpensAfterRepeatedFailuresAndStopsCallingTheService() {
        CircuitBreakerConfig breaker = CircuitBreakerConfig.from(ResilientCaller.defaultBreakerConfig())
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .build();
        ResilientCaller caller = new ResilientCaller(breaker, ResilientCaller.defaultRetryConfig(Duration.ofMillis(1)));
        AtomicInteger calls = new AtomicInteger();

        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> caller.call(ExternalService.OSV, () -> {
                calls.incrementAndGet();
                throw new ResourceAccessException("timeout");
            })).isInstanceOf(ExternalServiceException.class);
        }
        int callsWhenOpened = calls.get();

        assertThat(caller.state(ExternalService.OSV)).isEqualTo(CircuitBreaker.State.OPEN);
        assertThatThrownBy(() -> caller.call(ExternalService.OSV, calls::incrementAndGet))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageContaining("OSV.dev");
        assertThat(calls.get()).isEqualTo(callsWhenOpened);
        assertThat(caller.state(ExternalService.NPM_REGISTRY)).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void clientErrorsAreNotRetried() {
        ResilientCaller caller = TestIntegrations.caller();
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> caller.call(ExternalService.OSV, () -> {
            calls.incrementAndGet();
            throw new IllegalArgumentException("resposta inesperada");
        })).isInstanceOf(ExternalServiceException.class);

        assertThat(calls.get()).isEqualTo(1);
    }
}
