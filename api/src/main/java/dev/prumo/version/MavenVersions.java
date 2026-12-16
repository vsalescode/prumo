package dev.prumo.version;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.maven.artifact.versioning.ComparableVersion;

/** Regras de versão do Maven: ordenação igual à do próprio Maven e detecção de versões não estáveis. */
public final class MavenVersions {

    /** Qualificadores de versões não estáveis: alpha, beta, RC, milestone, snapshot, preview etc. */
    private static final Pattern UNSTABLE = Pattern.compile(
            "(?i)(^|[.\\-_\\d])(alpha|beta|a|b|rc|cr|m|milestone|snapshot|preview|ea|dev|pre)([.\\-_]?\\d*)($|[.\\-_])");
    /** Sabor no fim da versão, como em {@code 33.0.0-jre} e {@code 33.0.0-android}. */
    private static final Pattern FLAVOR = Pattern.compile("-([A-Za-z]+)$");
    private static final List<String> NOT_A_FLAVOR = List.of("final", "ga", "release");
    private static final Pattern NUMBERS = Pattern.compile("^(\\d+)(?:\\.(\\d+))?");

    private MavenVersions() {
    }

    /** A própria versão, se for exata; vazio para intervalos como {@code [1.0,2.0)}. */
    public static Optional<String> concrete(String version) {
        if (version == null || version.isBlank() || version.startsWith("[") || version.startsWith("(")
                || version.contains(",")) {
            return Optional.empty();
        }
        return Optional.of(version.strip());
    }

    public static boolean isStable(String version) {
        return !UNSTABLE.matcher(version).find();
    }

    public static int compare(String a, String b) {
        return new ComparableVersion(a).compareTo(new ComparableVersion(b));
    }

    /**
     * Maior versão estável entre as publicadas. Se a versão usada tem um sabor ({@code -jre}),
     * só concorrem as versões com o mesmo sabor, para não sugerir {@code -android} a quem usa {@code -jre}.
     */
    public static Optional<String> latestStable(String declared, Collection<String> published) {
        List<String> stable = published.stream().filter(MavenVersions::isStable).toList();
        String flavor = declared == null ? null : flavor(declared);
        if (flavor != null) {
            List<String> sameFlavor = stable.stream().filter(v -> flavor.equals(flavor(v))).toList();
            if (!sameFlavor.isEmpty()) {
                stable = sameFlavor;
            }
        }
        return stable.stream().max(MavenVersions::compare);
    }

    /** Sabor da versão ({@code jre} em {@code 33.0.0-jre}), ou {@code null}. */
    public static String flavor(String version) {
        Matcher m = FLAVOR.matcher(version);
        if (!m.find() || NOT_A_FLAVOR.contains(m.group(1).toLowerCase())) {
            return null;
        }
        return m.group(1).toLowerCase();
    }

    /** Troca o sabor de {@code version} por {@code flavor}: {@code 33.7.2-android} vira {@code 33.7.2-jre}. */
    public static String withFlavor(String version, String flavor) {
        String current = flavor(version);
        if (current == null || flavor == null || current.equals(flavor)) {
            return version;
        }
        return version.substring(0, version.length() - current.length()) + flavor;
    }

    public static UpdateType updateType(String current, String latest) {
        if (compare(latest, current) <= 0) {
            return UpdateType.NONE;
        }
        Matcher c = NUMBERS.matcher(current);
        Matcher l = NUMBERS.matcher(latest);
        if (!c.find() || !l.find()) {
            return UpdateType.UNKNOWN;
        }
        return UpdateType.between(numbers(c), numbers(l));
    }

    private static int[] numbers(Matcher m) {
        return new int[] {
                Integer.parseInt(m.group(1)),
                m.group(2) == null ? 0 : Integer.parseInt(m.group(2))};
    }
}
