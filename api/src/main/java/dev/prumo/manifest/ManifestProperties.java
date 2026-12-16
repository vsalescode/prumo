package dev.prumo.manifest;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param maxLength tamanho máximo aceito para o manifesto colado, em caracteres */
@ConfigurationProperties("prumo.manifest")
public record ManifestProperties(int maxLength) {
}
