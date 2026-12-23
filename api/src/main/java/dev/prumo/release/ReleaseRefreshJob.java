package dev.prumo.release;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Monta o painel de versões ao subir e depois a cada {@code prumo.releases.refresh-interval}. A tarefa acorda a cada
 * {@code prumo.releases.retry-interval} e pergunta ao catálogo se já é hora: se algum produto falhou na última
 * rodada, a próxima vem nesse intervalo curto (que dobra a cada falha seguida), e não uma hora depois.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "prumo.releases.refresh-enabled", havingValue = "true")
public class ReleaseRefreshJob {

    private final ReleaseCatalog catalog;

    public ReleaseRefreshJob(ReleaseCatalog catalog) {
        this.catalog = catalog;
    }

    @Scheduled(fixedDelayString = "${prumo.releases.retry-interval:5m}", initialDelay = 0)
    public void refreshWhenDue() {
        if (catalog.refreshDue()) {
            catalog.refresh();
        }
    }
}
