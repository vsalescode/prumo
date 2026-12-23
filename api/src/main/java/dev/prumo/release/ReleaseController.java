package dev.prumo.release;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/releases")
@Tag(name = "Versões", description = "Versão recomendada de linguagens, frameworks e bancos de dados")
public class ReleaseController {

    /** As versões mudam pouco ao longo do dia; navegador e borda podem guardar a resposta por um tempo. */
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(30)).cachePublic();

    /** Um painel incompleto costuma ser passageiro; guardado por meia hora, esconderia a recuperação. */
    private static final CacheControl INCOMPLETE = CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic();

    private final ReleaseCatalog catalog;

    public ReleaseController(ReleaseCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    @Operation(summary = "Qual versão instalar de cada linguagem, framework e banco",
            description = "Para cada produto, o ciclo recomendado (o LTS mais novo com suporte ou, sem LTS, o mais "
                    + "novo com suporte), o mais novo quando é outro, e o mais antigo que ainda tem suporte. "
                    + "Os dados vêm do endoflife.date. Responde 503 com Retry-After enquanto a primeira "
                    + "atualização não termina.")
    public ResponseEntity<CurrentReleases> current() {
        CurrentReleases current = catalog.current();
        return ResponseEntity.ok().cacheControl(current.complete() ? CACHE : INCOMPLETE).body(current);
    }
}
