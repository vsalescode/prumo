package dev.prumo.integration;

/** Gravidade de uma vulnerabilidade, na escala do GitHub Advisory (a mais comum no OSV). */
public enum Severity {
    CRITICAL,
    HIGH,
    MEDIUM,
    LOW,
    /** O registro não informa a gravidade. */
    UNKNOWN;

    static Severity from(String text) {
        if (text == null) {
            return UNKNOWN;
        }
        return switch (text.strip().toUpperCase()) {
            case "CRITICAL" -> CRITICAL;
            case "HIGH" -> HIGH;
            case "MODERATE", "MEDIUM" -> MEDIUM;
            case "LOW" -> LOW;
            default -> UNKNOWN;
        };
    }
}
