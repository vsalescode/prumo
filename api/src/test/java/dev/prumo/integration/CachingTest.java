package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.support.NullValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.github.benmanes.caffeine.cache.Cache;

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
        MavenCentralClient mavenCentralClient(MockRestServiceServer server) {
            return new MavenCentralClient(builder, TestIntegrations.properties(), TestIntegrations.caller());
        }

        /** Com o maven-versions montado como na aplicação, para conferir o peso do que o Spring guarda. */
        @Bean
        CacheManager cacheManager() {
            CaffeineCacheManager manager = new CaffeineCacheManager();
            new IntegrationConfig()
                    .mavenVersionsByWeight(new MavenVersionsCacheProperties(null, null))
                    .customize(manager);
            return manager;
        }
    }

    @Autowired
    private NpmRegistryClient client;

    @Autowired
    private EndOfLifeClient endOfLife;

    @Autowired
    private MavenCentralClient maven;

    @Autowired
    private CacheManager caches;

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

    /**
     * O Spring desembrulha o Optional antes de guardar. Se o cache recebesse outro tipo, a lista não seria contada
     * e o limite de memória deixaria de valer sem nenhum outro teste quebrar.
     */
    @Test
    void theMavenCacheWeighsTheListSpringActuallyStores() {
        String metadata = "<metadata><versioning><versions><version>1.0.0</version><version>1.1.0</version>"
                + "<version>2.0.0</version></versions></versioning></metadata>";
        server.expect(once(), requestTo(TestIntegrations.MAVEN + "/org/acme/lib/maven-metadata.xml"))
                .andRespond(withSuccess(metadata, MediaType.APPLICATION_XML));
        server.expect(once(), requestTo(TestIntegrations.MAVEN + "/org/acme/nada/maven-metadata.xml"))
                .andRespond(withResourceNotFound());

        maven.versions("org.acme", "lib");
        maven.versions("org.acme", "lib");
        maven.versions("org.acme", "nada");

        Cache<Object, Object> cache = mavenVersions();
        // A segunda consulta ao lib veio do cache; o recordStats continua ligado no cache montado à parte.
        assertThat(cache.stats().hitCount()).isEqualTo(1);
        Object stored = cache.getIfPresent("org.acme:lib");
        assertThat(stored).isEqualTo(List.of("1.0.0", "1.1.0", "2.0.0"));
        assertThat(cache.getIfPresent("org.acme:nada")).isEqualTo(NullValue.INSTANCE);
        MavenVersionsWeigher weigher = new MavenVersionsWeigher();
        assertThat(weightedSize(cache)).isEqualTo(weigher.weigh("org.acme:lib", stored)
                + weigher.weigh("org.acme:nada", NullValue.INSTANCE));
        server.verify();
    }

    @SuppressWarnings("unchecked")
    private Cache<Object, Object> mavenVersions() {
        return (Cache<Object, Object>) caches.getCache(CacheNames.MAVEN_VERSIONS).getNativeCache();
    }

    private static long weightedSize(Cache<Object, Object> cache) {
        cache.cleanUp();
        return cache.policy().eviction().orElseThrow().weightedSize().orElseThrow();
    }
}
