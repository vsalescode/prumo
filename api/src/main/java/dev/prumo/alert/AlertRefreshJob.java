package dev.prumo.alert;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Atualiza as abas de alertas ao subir e depois a cada {@code prumo.alerts.refresh-interval}. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "prumo.alerts.refresh-enabled", havingValue = "true")
public class AlertRefreshJob {

    private final AlertFeeds feeds;

    public AlertRefreshJob(AlertFeeds feeds) {
        this.feeds = feeds;
    }

    @Scheduled(fixedDelayString = "${prumo.alerts.refresh-interval}", initialDelay = 0)
    public void refresh() {
        feeds.refresh();
    }
}
