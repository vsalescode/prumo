package dev.prumo.integration;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Endereço do código-fonte declarado por um pacote, reduzido a um link {@code https} que dá para abrir.
 *
 * <p>O npm aceita várias formas: {@code git+https://github.com/x/y.git}, {@code git://...}, {@code git@github.com:x/y},
 * {@code git+ssh://git@github.com/x/y}, e os atalhos {@code github:x/y} e {@code x/y}. O que não vira um {@code https}
 * com host fica de fora: o valor vem do autor do pacote e acaba num link na tela.
 */
final class RepositoryUrl {

    private static final Pattern SHORTCUT = Pattern.compile("(?:(github|gitlab|bitbucket):)?([\\w.\\-]+)/([\\w.\\-]+)");
    private static final Pattern SCP = Pattern.compile("git@([\\w.\\-]+):(.+)");
    private static final Set<String> CODE_HOSTS = Set.of("github.com", "gitlab.com", "bitbucket.org", "codeberg.org");

    private RepositoryUrl() {
    }

    /** @return o link {@code https}, ou {@code null} se não há endereço ou ele não é um {@code https} válido */
    static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String url = expandShortcut(raw.strip());
        // O esquema não diferencia maiúsculas: GIT+HTTPS:// vale o mesmo que git+https://.
        int colon = url.indexOf(':');
        if (colon > 0) {
            url = url.substring(0, colon).toLowerCase(Locale.ROOT) + url.substring(colon);
        }
        if (url.startsWith("git+")) {
            url = url.substring("git+".length());
        }
        if (url.startsWith("ssh://")) {
            url = fromSsh(url.substring("ssh://".length()));
        }
        Matcher scp = SCP.matcher(url);
        if (scp.matches()) {
            url = "https://" + scp.group(1) + "/" + scp.group(2);
        }
        if (url.startsWith("git://")) {
            url = "https://" + url.substring("git://".length());
        }
        // O .git sai também quando vem antes de um fragmento (#v1.0) ou de uma consulta.
        url = url.replaceFirst("\\.git(?=$|[#?])", "");
        try {
            URI uri = new URI(url);
            if ("http".equals(uri.getScheme()) && isCodeHostName(uri.getHost())) {
                // Pacote antigo declara http; nos hosts de código o mesmo endereço responde em https.
                uri = new URI("https:" + uri.getRawSchemeSpecificPart()
                        + (uri.getRawFragment() == null ? "" : "#" + uri.getRawFragment()));
            }
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                return null;
            }
            return uri.toString();
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /** Hosts de código conhecidos, para escolher entre os vários links que um projeto do PyPI declara. */
    static boolean isCodeHost(String url) {
        String normalized = normalize(url);
        return normalized != null && isCodeHostName(URI.create(normalized).getHost());
    }

    private static boolean isCodeHostName(String host) {
        return host != null && CODE_HOSTS.contains(host.toLowerCase(Locale.ROOT));
    }

    /** Atalhos do npm: {@code github:x/y}, {@code gitlab:x/y}, {@code bitbucket:x/y} e {@code x/y} (GitHub). */
    private static String expandShortcut(String url) {
        Matcher shortcut = SHORTCUT.matcher(url);
        if (!shortcut.matches()) {
            return url;
        }
        String host = switch (shortcut.group(1) == null ? "github" : shortcut.group(1)) {
            case "gitlab" -> "gitlab.com";
            case "bitbucket" -> "bitbucket.org";
            default -> "github.com";
        };
        return "https://" + host + "/" + shortcut.group(2) + "/" + shortcut.group(3);
    }

    /**
     * Endereço ssh sem o {@code ssh://}: tira o usuário ({@code git@}) e troca os dois-pontos do jeito scp
     * ({@code host:dono/repo}, comum escrito à mão) pela barra. Dois-pontos seguidos de porta ficam.
     */
    private static String fromSsh(String rest) {
        int at = rest.indexOf('@');
        int slash = rest.indexOf('/');
        if (at >= 0 && (slash < 0 || at < slash)) {
            rest = rest.substring(at + 1);
        }
        return "https://" + rest.replaceFirst("^([^/:]+):(?!\\d+(/|$))", "$1/");
    }
}
