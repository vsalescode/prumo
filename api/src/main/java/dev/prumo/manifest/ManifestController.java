package dev.prumo.manifest;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/manifests")
@Tag(name = "Manifestos", description = "Leitura de pom.xml e package.json")
public class ManifestController {

    private final ManifestService service;

    public ManifestController(ManifestService service) {
        this.service = service;
    }

    @PostMapping("/parse")
    @Operation(summary = "Lista as dependências declaradas no manifesto colado")
    public ParseResponse parse(@Valid @RequestBody ParseRequest request) {
        List<Dependency> dependencies = service.parse(request.type(), request.content());
        return new ParseResponse(request.type(), dependencies.size(), dependencies);
    }

    public record ParseRequest(@NotNull Ecosystem type, @NotBlank String content) {
    }

    public record ParseResponse(Ecosystem type, int count, List<Dependency> dependencies) {
    }
}
