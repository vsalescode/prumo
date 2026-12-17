package dev.prumo.integration;

import java.time.Duration;

/** Configuração dos clientes para testes: endereços falsos e retry sem espera. */
final class TestIntegrations {

    static final String MAVEN = "https://maven.test/maven2";
    static final String NPM = "https://npm.test";
    static final String OSV = "https://osv.test";
    static final String EOL = "https://eol.test";

    private TestIntegrations() {
    }

    static IntegrationProperties properties() {
        return new IntegrationProperties(MAVEN, NPM, OSV, EOL);
    }

    static ResilientCaller caller() {
        return new ResilientCaller(ResilientCaller.defaultBreakerConfig(),
                ResilientCaller.defaultRetryConfig(Duration.ofMillis(1)));
    }
}
