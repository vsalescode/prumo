package dev.prumo.integration;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import dev.prumo.support.SecureXml;

/** Versões publicadas de um artefato, lidas do {@code maven-metadata.xml} do Maven Central (docs/adr/0006). */
@Component
public class MavenCentralClient {

    private static final Pattern COORDINATE_PART = Pattern.compile("[A-Za-z0-9_.\\-]+");

    private final RestClient rest;
    private final String baseUrl;
    private final ResilientCaller caller;

    public MavenCentralClient(RestClient.Builder builder, IntegrationProperties properties, ResilientCaller caller) {
        this.rest = builder.build();
        this.baseUrl = properties.mavenCentralUrl();
        this.caller = caller;
    }

    /** Todas as versões publicadas, ou vazio se o artefato não existe no Maven Central. */
    @Cacheable(cacheNames = CacheNames.MAVEN_VERSIONS, key = "#groupId + ':' + #artifactId")
    public Optional<List<String>> versions(String groupId, String artifactId) {
        if (!isValid(groupId) || !isValid(artifactId)) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/" + groupId.replace('.', '/') + "/" + artifactId + "/maven-metadata.xml");
        return caller.call(ExternalService.MAVEN_CENTRAL, () -> {
            try {
                String xml = rest.get().uri(uri).retrieve().body(String.class);
                return xml == null ? Optional.empty() : Optional.of(parseVersions(xml));
            } catch (HttpClientErrorException.NotFound e) {
                return Optional.empty();
            }
        });
    }

    static List<String> parseVersions(String xml) {
        Document doc;
        try {
            doc = SecureXml.parse(xml);
        } catch (SAXException | IOException e) {
            throw new IllegalStateException("maven-metadata.xml inválido", e);
        }
        List<String> versions = new ArrayList<>();
        NodeList nodes = doc.getElementsByTagName("version");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element element = (Element) nodes.item(i);
            // Só as de <versioning><versions>; o <version> solto na raiz é de outra coisa.
            if ("versions".equals(element.getParentNode().getNodeName())) {
                versions.add(element.getTextContent().strip());
            }
        }
        return List.copyOf(versions);
    }

    /** A coordenada vem do manifesto do usuário: só letras, dígitos, ponto, hífen e sublinhado. */
    private static boolean isValid(String part) {
        return part != null && COORDINATE_PART.matcher(part).matches() && !part.contains("..");
    }
}
