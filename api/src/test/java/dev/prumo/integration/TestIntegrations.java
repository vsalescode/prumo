package dev.prumo.integration;

import java.time.Duration;

/** Configuração dos clientes para testes: endereços falsos e retry sem espera. */
final class TestIntegrations {

    static final String MAVEN = "https://maven.test/maven2";
    static final String NPM = "https://npm.test";
    static final String NPM_DOWNLOADS = "https://npm-downloads.test";
    static final String PYPI = "https://pypi.test";
    static final String OSV = "https://osv.test";
    static final String EOL = "https://eol.test";
    static final String GITHUB = "https://github.test";

    private TestIntegrations() {
    }

    static IntegrationProperties properties() {
        return new IntegrationProperties(MAVEN, NPM, NPM_DOWNLOADS, PYPI, OSV, EOL, GITHUB, null);
    }

    static ResilientCaller caller() {
        return new ResilientCaller(ResilientCaller.defaultBreakerConfig(),
                ResilientCaller.defaultRetryConfig(Duration.ofMillis(1)));
    }
}
