package dev.prumo.release;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Monta o painel de versões ao subir e depois a cada {@code prumo.releases.refresh-interval}. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "prumo.releases.refresh-enabled", havingValue = "true")
public class ReleaseRefreshJob {

    private final ReleaseCatalog catalog;

    public ReleaseRefreshJob(ReleaseCatalog catalog) {
        this.catalog = catalog;
    }

    @Scheduled(fixedDelayString = "${prumo.releases.refresh-interval}", initialDelay = 0)
    public void refresh() {
        catalog.refresh();
    }
}
