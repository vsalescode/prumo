package dev.prumo.integration;

import java.time.Clock;

import org.springframework.boot.cache.autoconfigure.CacheManagerCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;

@Configuration(proxyBeanMethods = false)
@EnableCaching
public class IntegrationConfig {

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

    static Caffeine<Object, Object> mavenVersionsCache(MavenVersionsCacheProperties properties) {
        return Caffeine.newBuilder()
                .maximumWeight(properties.maxSize().toBytes())
                .weigher(new MavenVersionsWeigher())
                .expireAfterWrite(properties.ttl())
                .recordStats();
    }
}
