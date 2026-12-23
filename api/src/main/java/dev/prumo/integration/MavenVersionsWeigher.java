package dev.prumo.integration;

import java.util.List;

import com.github.benmanes.caffeine.cache.Weigher;

/**
 * Estima, em bytes, quanto cada entrada do {@code maven-versions} ocupa no heap. A conta segue o layout da JVM de 64
 * bits com referências comprimidas e strings compactas: cabeçalhos de 12 a 16 bytes e
 * objetos alinhados em 8.
 *
 * <p>Toda entrada paga o nó do cache e a chave, mesmo um artefato que não existe (guardado como {@code NullValue}).
 * Sem isso, coordenadas inventadas num manifesto encheriam o cache quase de graça.
 */
final class MavenVersionsWeigher implements Weigher<Object, Object> {

    /** Nó do Caffeine com validade e peso, mais o nó e a posição na tabela do ConcurrentHashMap por baixo. */
    static final int ENTRY = 112;

    @Override
    public int weigh(Object key, Object value) {
        long bytes = ENTRY + (key instanceof String coordinate ? string(coordinate) : 16);
        if (value instanceof List<?> versions) {
            // O objeto da lista do List.copyOf (24 bytes) e o array de referências.
            bytes += 24 + align(16 + 4L * versions.size());
            for (Object version : versions) {
                bytes += version instanceof String text ? string(text) : 16;
            }
        }
        return (int) Math.min(bytes, Integer.MAX_VALUE);
    }

    /**
     * O objeto String (24 bytes) e o array de bytes por trás dele: um byte por caractere, ou dois quando algum
     * caractere fica fora do Latin-1. A chave vem do manifesto do usuário e pode ter qualquer caractere.
     */
    static long string(String text) {
        int bytesPerChar = text.chars().allMatch(c -> c <= 0xFF) ? 1 : 2;
        return 24 + align(16 + (long) bytesPerChar * text.length());
    }

    private static long align(long bytes) {
        return (bytes + 7) & ~7L;
    }
}
