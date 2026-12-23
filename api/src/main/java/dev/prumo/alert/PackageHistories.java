package dev.prumo.alert;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.prumo.integration.MavenCentralClient;
import dev.prumo.integration.NpmRegistryClient;
import dev.prumo.integration.PackageHistory;
import dev.prumo.integration.PypiClient;

/** Histórico de um pacote no registro do seu ecossistema. */
@Component
class PackageHistories {

    private final NpmRegistryClient npm;
    private final PypiClient pypi;
    private final MavenCentralClient maven;

    PackageHistories(NpmRegistryClient npm, PypiClient pypi, MavenCentralClient maven) {
        this.npm = npm;
        this.pypi = pypi;
        this.maven = maven;
    }

    /**
     * @param name nome no formato do GitHub: {@code groupId:artifactId} no Maven
     * @return vazio se o pacote não existe no registro
     */
    Optional<PackageHistory> lookup(AlertEcosystem ecosystem, String name) {
        return switch (ecosystem) {
            case NPM -> npm.history(name);
            case PYPI -> pypi.history(name);
            case MAVEN -> {
                int colon = name.indexOf(':');
                if (colon <= 0) {
                    yield Optional.empty();
                }
                yield maven.history(name.substring(0, colon), name.substring(colon + 1));
            }
        };
    }
}
