package dev.prumo.version;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versão no formato <a href="https://semver.org/">Semantic Versioning 2.0</a>, usada pelo npm.
 *
 * <p>O {@link #parse} é tolerante: aceita {@code v} na frente e completa {@code 1} ou {@code 1.2} com zeros.
 * Metadados de build ({@code +abc}) são ignorados na comparação, como manda a especificação.
 */
public record SemVer(int major, int minor, int patch, String prerelease) implements Comparable<SemVer> {

    private static final Pattern FORMAT = Pattern.compile(
            "v?(\\d{1,9})(?:\\.(\\d{1,9}))?(?:\\.(\\d{1,9}))?(?:-([0-9A-Za-z.-]+))?(?:\\+[0-9A-Za-z.-]+)?");

    public static Optional<SemVer> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher m = FORMAT.matcher(text.strip());
        if (!m.matches()) {
            return Optional.empty();
        }
        return Optional.of(new SemVer(
                Integer.parseInt(m.group(1)),
                m.group(2) == null ? 0 : Integer.parseInt(m.group(2)),
                m.group(3) == null ? 0 : Integer.parseInt(m.group(3)),
                m.group(4)));
    }

    public boolean isPrerelease() {
        return prerelease != null;
    }

    @Override
    public int compareTo(SemVer other) {
        int c = Integer.compare(major, other.major);
        if (c == 0) {
            c = Integer.compare(minor, other.minor);
        }
        if (c == 0) {
            c = Integer.compare(patch, other.patch);
        }
        if (c != 0) {
            return c;
        }
        // Sem pré-release vem depois: 1.0.0-rc.1 < 1.0.0.
        if (prerelease == null || other.prerelease == null) {
            return prerelease == null ? (other.prerelease == null ? 0 : 1) : -1;
        }
        return comparePrerelease(prerelease, other.prerelease);
    }

    private static int comparePrerelease(String a, String b) {
        String[] left = a.split("\\.");
        String[] right = b.split("\\.");
        for (int i = 0; i < Math.min(left.length, right.length); i++) {
            boolean leftNumeric = left[i].chars().allMatch(Character::isDigit);
            boolean rightNumeric = right[i].chars().allMatch(Character::isDigit);
            int c;
            if (leftNumeric && rightNumeric) {
                c = Long.compare(Long.parseLong(left[i]), Long.parseLong(right[i]));
            } else if (leftNumeric != rightNumeric) {
                c = leftNumeric ? -1 : 1; // identificador numérico tem precedência menor
            } else {
                c = left[i].compareTo(right[i]);
            }
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(left.length, right.length);
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch + (prerelease == null ? "" : "-" + prerelease);
    }
}
