package dev.prumo.check;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/package-checks")
@Tag(name = "Verificação de pacotes", description = "Esse pacote existe mesmo?")
public class PackageCheckController {

    private final PackageChecker checker;

    public PackageCheckController(PackageChecker checker) {
        this.checker = checker;
    }

    @PostMapping
    @Operation(summary = "Verifica uma lista de pacotes antes de instalar",
            description = "Para cada nome, consulta o registro (npm ou PyPI) e o malware conhecido no OSV.dev, e "
                    + "devolve um veredito: NOT_FOUND, MALICIOUS, SUSPICIOUS, ESTABLISHED ou UNCHECKED, com os "
                    + "sinais que pesaram. Aceita até o limite configurado (50 por padrão), sem nomes repetidos.")
    public PackageCheckReport check(@Valid @RequestBody PackageCheckRequest request) {
        return new PackageCheckReport(request.ecosystem(), checker.check(request.ecosystem(), request.names()));
    }

    /** @param names nomes já separados, sem espaços em volta */
    public record PackageCheckRequest(@NotNull CheckEcosystem ecosystem, @NotEmpty List<String> names) {
    }

    /** @param packages um resultado por nome pedido, na mesma ordem */
    public record PackageCheckReport(CheckEcosystem ecosystem, List<PackageCheck> packages) {
    }
}
