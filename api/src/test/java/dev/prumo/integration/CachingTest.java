package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Confere que o {@code @Cacheable} dos clientes funciona através do proxy do Spring. */
@SpringJUnitConfig
class CachingTest {

    @Configuration
    @EnableCaching
    static class Config {

        private final RestClient.Builder builder = RestClient.builder();

        @Bean
        MockRestServiceServer server() {
            return MockRestServiceServer.bindTo(builder).build();
        }

        @Bean
        NpmRegistryClient npmRegistryClient(MockRestServiceServer server) {
            return new NpmRegistryClient(builder, TestIntegrations.properties(), TestIntegrations.caller());
        }

        @Bean
        EndOfLifeClient endOfLifeClient(MockRestServiceServer server) {
            return new EndOfLifeClient(builder, TestIntegrations.properties(), TestIntegrations.caller());
        }

        @Bean
        CacheManager cacheManager() {
            return new CaffeineCacheManager();
        }
    }

    @Autowired
    private NpmRegistryClient client;

    @Autowired
    private EndOfLifeClient endOfLife;

    @Autowired
    private MockRestServiceServer server;

    /** O servidor falso é do contexto, compartilhado entre os testes. */
    @BeforeEach
    void resetServer() {
        server.reset();
    }

    @Test
    void secondLookupDoesNotCallTheRegistry() {
        server.expect(once(), requestTo(TestIntegrations.NPM + "/react/latest"))
                .andRespond(withSuccess("{\"version\":\"19.3.1\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(TestIntegrations.NPM + "/nao-existe-xyz/latest"))
                .andRespond(withResourceNotFound());

        assertThat(client.latestVersion("react")).contains("19.3.1");
        assertThat(client.latestVersion("react")).contains("19.3.1");
        // "Não existe" também fica em cache, para não perguntar de novo a cada análise.
        assertThat(client.latestVersion("nao-existe-xyz")).isEmpty();
        assertThat(client.latestVersion("nao-existe-xyz")).isEmpty();
        server.verify();
    }

    @Test
    void theAnalysisReusesTheCachedCyclesButThePanelAlwaysAsksTheSource() {
        String body = "[{\"cycle\":\"4.2\",\"eol\":\"2027-12-31\"}]";
        server.expect(times(3), requestTo(TestIntegrations.EOL + "/api/spring-boot.json"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        endOfLife.cycles("spring-boot");
        endOfLife.cycles("spring-boot");
        endOfLife.releaseCycles("spring-boot");
        endOfLife.releaseCycles("spring-boot");

        // Uma ida da análise, que depois lê do cache, e duas do painel.
        server.verify();
    }
}
