package dev.prumo.integration;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Endereço do código-fonte declarado por um pacote, reduzido a um link {@code https} que dá para abrir.
 *
 * <p>O npm aceita várias formas: {@code git+https://github.com/x/y.git}, {@code git://...}, {@code git@github.com:x/y},
 * e os atalhos {@code github:x/y} e {@code x/y}. O que não vira um {@code https} com host fica de fora: o valor vem do
 * autor do pacote e acaba num link na tela.
 */
final class RepositoryUrl {

    private static final Pattern SHORTCUT = Pattern.compile("(?:(github|gitlab|bitbucket):)?([\\w.\\-]+)/([\\w.\\-]+)");
    private static final Pattern SCP = Pattern.compile("git@([\\w.\\-]+):(.+)");

    private RepositoryUrl() {
    }

    /** @return o link {@code https}, ou {@code null} se não há endereço ou ele não é um {@code https} válido */
    static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String url = raw.strip();
        Matcher shortcut = SHORTCUT.matcher(url);
        if (shortcut.matches()) {
            String host = switch (shortcut.group(1) == null ? "github" : shortcut.group(1)) {
                case "gitlab" -> "gitlab.com";
                case "bitbucket" -> "bitbucket.org";
                default -> "github.com";
            };
            url = "https://" + host + "/" + shortcut.group(2) + "/" + shortcut.group(3);
        }
        if (url.startsWith("git+")) {
            url = url.substring("git+".length());
        }
        Matcher scp = SCP.matcher(url);
        if (scp.matches()) {
            url = "https://" + scp.group(1) + "/" + scp.group(2);
        }
        if (url.startsWith("git://") || url.startsWith("ssh://git@")) {
            url = "https://" + url.substring(url.indexOf("://") + 3).replaceFirst("^git@", "");
        }
        if (url.endsWith(".git")) {
            url = url.substring(0, url.length() - ".git".length());
        }
        try {
            URI uri = new URI(url);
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
        if (normalized == null) {
            return false;
        }
        String host = URI.create(normalized).getHost().toLowerCase(Locale.ROOT);
        return host.equals("github.com") || host.equals("gitlab.com") || host.equals("bitbucket.org")
                || host.equals("codeberg.org");
    }
}
