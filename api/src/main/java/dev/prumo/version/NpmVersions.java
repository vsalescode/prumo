package dev.prumo.version;

import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Regras de versão do npm: intervalos do {@code package.json} e comparação semver. */
public final class NpmVersions {

    private static final Pattern WILDCARD = Pattern.compile("[xX*]");
    private static final Pattern COMPARATOR = Pattern.compile("^(\\^|~>?|>=|<=|>|<|=)?\\s*(.+)$");

    private NpmVersions() {
    }

    /**
     * Versão mínima que o intervalo aceita, que é a usada para procurar vulnerabilidades (docs/adr/0005).
     *
     * <p>Exemplos: {@code ^1.2.3} → {@code 1.2.3}; {@code ~1.2} → {@code 1.2.0}; {@code 1.x} → {@code 1.0.0};
     * {@code >=2 <3} → {@code 2.0.0}; {@code ^16 || ^18} → {@code 18.0.0} (a maior alternativa).
     * Vazio para o que não é versão de registro: {@code *}, {@code latest}, URLs, {@code git+...},
     * {@code file:}, {@code workspace:} e intervalos só com limite superior ({@code <2}).
     */
    public static Optional<String> concrete(String range) {
        if (range == null || range.isBlank() || range.contains(":") || range.contains("/")) {
            return Optional.empty();
        }
        return Stream.of(range.split("\\|\\|"))
                .map(NpmVersions::lowerBound)
                .flatMap(Optional::stream)
                .max(Comparator.naturalOrder())
                .map(SemVer::toString);
    }

    private static Optional<SemVer> lowerBound(String alternative) {
        String text = alternative.strip();
        int hyphen = text.indexOf(" - ");
        if (hyphen > 0) {
            text = text.substring(0, hyphen); // "1.2.3 - 2.0.0": vale o lado esquerdo
        }
        // ">=1.2.0 <2.0.0": o primeiro comparador que dá um limite inferior.
        for (String part : text.split("\\s+")) {
            var m = COMPARATOR.matcher(part);
            if (!m.matches() || "<".equals(m.group(1)) || "<=".equals(m.group(1))) {
                continue;
            }
            String version = m.group(2);
            if (WILDCARD.matcher(version.substring(0, 1)).matches()) {
                return Optional.empty(); // "*" ou "x": qualquer versão
            }
            // "1.2.x" e "1.*" viram "1.2.0" e "1.0.0".
            String[] pieces = version.split("\\.");
            StringBuilder normalized = new StringBuilder();
            for (String piece : pieces) {
                if (WILDCARD.matcher(piece).matches()) {
                    break;
                }
                normalized.append(normalized.isEmpty() ? "" : ".").append(piece);
            }
            return SemVer.parse(normalized.toString());
        }
        return Optional.empty();
    }

    /**
     * Se o intervalo já aceita {@code version}: aí um {@code npm install} novo pega essa versão e a dependência
     * não está atrasada. Entende os formatos simples ({@code ^}, {@code ~}, {@code >=}, {@code 1.x}, exata);
     * para os demais devolve {@code false}.
     */
    public static boolean allows(String range, String version) {
        Optional<SemVer> target = SemVer.parse(version);
        if (range == null || target.isEmpty() || range.contains("||") || range.strip().contains(" ")) {
            return false;
        }
        String text = range.strip();
        Optional<SemVer> base = concrete(text).flatMap(SemVer::parse);
        if (base.isEmpty() || target.get().compareTo(base.get()) < 0) {
            return false;
        }
        SemVer b = base.get();
        SemVer t = target.get();
        if (text.startsWith(">=") || text.startsWith(">")) {
            return true;
        }
        if (text.startsWith("^")) {
            if (b.major() > 0) {
                return t.major() == b.major();
            }
            return b.minor() > 0 ? t.major() == 0 && t.minor() == b.minor() : t.equals(b);
        }
        if (text.startsWith("~")) {
            return t.major() == b.major() && t.minor() == b.minor();
        }
        // Exata ou com curinga: as partes numéricas escritas têm de bater.
        String[] written = text.replaceFirst("^[=v]+", "").split("\\.");
        int[] parts = {t.major(), t.minor(), t.patch()};
        for (int i = 0; i < Math.min(written.length, 3); i++) {
            if (WILDCARD.matcher(written[i]).matches()) {
                return true;
            }
            if (!written[i].matches("\\d+") || Integer.parseInt(written[i]) != parts[i]) {
                return false;
            }
        }
        return written.length < 3 || t.equals(b);
    }

    public static boolean isStable(String version) {
        return SemVer.parse(version).map(v -> !v.isPrerelease()).orElse(false);
    }

    public static int compare(String a, String b) {
        return SemVer.parse(a).orElseThrow().compareTo(SemVer.parse(b).orElseThrow());
    }

    public static UpdateType updateType(String current, String latest) {
        Optional<SemVer> c = SemVer.parse(current);
        Optional<SemVer> l = SemVer.parse(latest);
        if (c.isEmpty() || l.isEmpty()) {
            return UpdateType.UNKNOWN;
        }
        if (l.get().compareTo(c.get()) <= 0) {
            return UpdateType.NONE;
        }
        return UpdateType.between(
                new int[] {c.get().major(), c.get().minor()},
                new int[] {l.get().major(), l.get().minor()});
    }
}
