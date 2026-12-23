package dev.prumo.web;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param analysesPerWindow análises que um mesmo IP pode pedir dentro de {@code window}
 * @param checksPerWindow   verificações de pacotes que um mesmo IP pode pedir dentro de {@code window}
 * @param window            janela de reposição: o balde enche de novo aos poucos ao longo dela
 * @param maxTrackedClients quantos baldes ficam em memória ao mesmo tempo; cada IP tem um por rota limitada
 */
@ConfigurationProperties("prumo.rate-limit")
public record RateLimitProperties(int analysesPerWindow, int checksPerWindow, Duration window,
                                  int maxTrackedClients) {
}
