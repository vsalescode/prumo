package dev.prumo.alert;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/alerts")
@Tag(name = "Alertas", description = "Pacotes comprometidos e vulnerabilidades publicados nos últimos dias")
public class AlertController {

    /** Navegador e borda podem guardar a resposta por pouco tempo; a cópia do servidor muda a cada atualização. */
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic();

    private final AlertFeeds feeds;

    public AlertController(AlertFeeds feeds) {
        this.feeds = feeds;
    }

    @GetMapping("/compromised")
    @Operation(summary = "Pacotes comprometidos mais recentes",
            description = "Pacotes maliciosos e versões sequestradas publicados no GitHub Advisory Database, "
                    + "com o histórico do pacote no registro para separar um caso do outro.")
    public ResponseEntity<CompromisedReport> compromised(@RequestParam AlertEcosystem ecosystem) {
        return ResponseEntity.ok().cacheControl(CACHE).body(feeds.compromised(ecosystem));
    }

    @GetMapping("/vulnerabilities")
    @Operation(summary = "Vulnerabilidades mais recentes",
            description = "Vulnerabilidades revisadas publicadas no GitHub Advisory Database, com a faixa afetada "
                    + "e a versão que corrige.")
    public ResponseEntity<VulnerabilitiesReport> vulnerabilities(@RequestParam AlertEcosystem ecosystem) {
        return ResponseEntity.ok().cacheControl(CACHE).body(feeds.vulnerabilities(ecosystem));
    }
}
