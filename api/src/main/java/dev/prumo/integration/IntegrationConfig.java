package dev.prumo.integration;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.cache.autoconfigure.CacheManagerCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;

@Configuration(proxyBeanMethods = false)
@EnableCaching
public class IntegrationConfig {

    /** Validade dos caches que só a verificação de pacotes usa. */
    static final Duration CHECK_TTL = Duration.ofMinutes(30);

    @Bean
    ResilientCaller resilientCaller() {
        return ResilientCaller.withDefaults();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * O limite de 5.000 entradas do spec conta artefatos, e um artefato do Maven pode ter mais de 1.900 versões
     * (os SDKs da AWS, por exemplo). Cheio só deles, o {@code maven-versions} passaria de 500 MB. Aqui o limite
     * passa a ser o heap estimado de cada entrada, o que dá um teto de memória mesmo com coordenadas inventadas.
     */
    @Bean
    CacheManagerCustomizer<CaffeineCacheManager> mavenVersionsByWeight(MavenVersionsCacheProperties properties) {
        return manager -> manager.registerCustomCache(CacheNames.MAVEN_VERSIONS,
                mavenVersionsCache(properties).build());
    }

    /**
     * A verificação de pacotes vale pelo que acabou de mudar: um sequestro que o OSV registrou há pouco, ou o npm
     * trocando o pacote pelo marcador de segurança. Seis horas de cache esconderiam isso, então os caches que só ela usa
     * duram {@link #CHECK_TTL}.
     */
    @Bean
    CacheManagerCustomizer<CaffeineCacheManager> shortLivedCheckCaches() {
        return manager -> {
            for (String name : List.of(CacheNames.OSV_MALWARE, CacheNames.NPM_MANIFEST, CacheNames.PYPI_PROJECT)) {
                manager.registerCustomCache(name, Caffeine.newBuilder()
                        .maximumSize(5_000)
                        .expireAfterWrite(CHECK_TTL)
                        .recordStats()
                        .build());
            }
        };
    }

    static Caffeine<Object, Object> mavenVersionsCache(MavenVersionsCacheProperties properties) {
        return Caffeine.newBuilder()
                .maximumWeight(properties.maxSize().toBytes())
                .weigher(new MavenVersionsWeigher())
                .expireAfterWrite(properties.ttl())
                .recordStats();
    }
}
