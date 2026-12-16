package dev.prumo.integration;

import java.time.Clock;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
}
