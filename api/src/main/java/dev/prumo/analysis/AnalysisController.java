package dev.prumo.analysis;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.prumo.manifest.Ecosystem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/analyses")
@Tag(name = "Análises", description = "Relatório de saúde das dependências")
public class AnalysisController {

    private final AnalysisService service;

    public AnalysisController(AnalysisService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Analisa o manifesto colado",
            description = "Consulta versões no Maven Central ou no npm registry, vulnerabilidades no OSV.dev "
                    + "e fim de suporte no endoflife.date, e devolve o relatório com a nota de saúde.")
    public AnalysisReport analyze(@Valid @RequestBody AnalysisRequest request) {
        return service.analyze(request.type(), request.content());
    }

    public record AnalysisRequest(@NotNull Ecosystem type, @NotBlank String content) {
    }
}
