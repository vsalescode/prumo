package dev.prumo.integration;

import java.time.Instant;

/**
 * Quanto tempo um pacote tem no registro.
 *
 * @param firstPublished primeira publicação, ou {@code null} quando o registro não informa (Maven Central)
 * @param versions       quantas versões o registro conhece
 */
public record PackageHistory(Instant firstPublished, int versions) {
}
