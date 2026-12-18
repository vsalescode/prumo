package dev.prumo.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.sun.net.httpserver.HttpServer;

class KeepAliveTest {

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/actuator/health/liveness", exchange -> {
            hits.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/actuator/health/liveness";
    }

    private final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(KeepAlive.class);

    @Test
    void staysOffWithoutUrl() {
        context.run(ctx -> assertThat(ctx).doesNotHaveBean(KeepAlive.class));
        context.withPropertyValues("prumo.keep-alive.url=").run(ctx -> assertThat(ctx).doesNotHaveBean(KeepAlive.class));
    }

    @Test
    void turnsOnWithUrl() {
        context.withPropertyValues("prumo.keep-alive.url=" + url()).run(ctx -> assertThat(ctx).hasSingleBean(KeepAlive.class));
    }

    @Test
    void callsTheConfiguredUrl() {
        new KeepAlive(url()).ping();

        assertThat(hits).hasValue(1);
    }

    @Test
    void doesNotThrowWhenTargetIsDown() {
        String down = url();
        server.stop(0);

        assertThatNoException().isThrownBy(() -> new KeepAlive(down).ping());
    }

    @Test
    void runsOnTheConfiguredInterval() {
        context.withPropertyValues("prumo.keep-alive.url=" + url(), "prumo.keep-alive.interval=200ms")
                .run(ctx -> {
                    Thread.sleep(1_000);
                    assertThat(hits.get()).isGreaterThanOrEqualTo(2);
                });
    }
}
