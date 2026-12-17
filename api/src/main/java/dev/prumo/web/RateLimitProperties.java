package dev.prumo.web;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param analysesPerWindow análises que um mesmo IP pode pedir dentro de {@code window}
 * @param window            janela de reposição: o balde enche de novo aos poucos ao longo dela
 * @param maxTrackedClients quantos IPs ficam em memória ao mesmo tempo
 */
@ConfigurationProperties("prumo.rate-limit")
public record RateLimitProperties(int analysesPerWindow, Duration window, int maxTrackedClients) {
}
