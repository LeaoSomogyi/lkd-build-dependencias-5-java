package br.com.leaosomogyi.lkd.builddependencias.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.leaosomogyi.lkd.builddependencias.core.LockReport;
import br.com.leaosomogyi.lkd.builddependencias.dto.BuildInfoResponse;
import br.com.leaosomogyi.lkd.builddependencias.dto.DependenciesResponse;
import br.com.leaosomogyi.lkd.builddependencias.dto.WhyResponse;
import br.com.leaosomogyi.lkd.builddependencias.service.BuildInfoService;
import br.com.leaosomogyi.lkd.builddependencias.service.DependencyService;
import br.com.leaosomogyi.lkd.builddependencias.web.MissingParameterException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * "De que o meu app é feito?", respondido pelo próprio app.
 * <p>
 * Falta uma rota aqui, e é de propósito: {@code GET /api/build/sbom/application} (peça 4) não tem código. Quem responde é
 * o endpoint {@code sbom} do Actuator, com o base-path trocado para {@code /api/build} no {@code application.yml}. No
 * .NET essa rota é um controller escrito à mão.
 */
@RestController
@RequestMapping("/api/build")
@Tag(name = "Build", description = "Identidade, dependências, SBOM e lock do artefato em execução")
public class BuildController {

    private final BuildInfoService buildInfoService;
    private final DependencyService dependencyService;

    public BuildController(BuildInfoService buildInfoService, DependencyService dependencyService) {
        this.buildInfoService = buildInfoService;
        this.dependencyService = dependencyService;
    }

    @GetMapping("/info")
    @Operation(summary = "Peça 1: versão e commit gravados no artefato")
    public BuildInfoResponse info() {
        return buildInfoService.info();
    }

    @GetMapping("/dependencies")
    @Operation(summary = "Peça 2: pacotes de terceiros que estão em execução (diretos e transitivos)")
    public DependenciesResponse dependencies(
            @Parameter(description = "Máximo de itens (padrão 500, ajustado para [1, 500]). Não altera total nem direct.")
            @RequestParam(name = "limit", required = false) Integer limit) {
        return dependencyService.list(limit);
    }

    /** {@code required = false} para o 400 ser o NOSSO ("Missing parameter"), igual no .NET, e não o padrão do Spring. */
    @GetMapping("/dependencies/why")
    @Operation(summary = "Peça 3: por que este pacote está aqui? (caminho mais curto desde o app)")
    public WhyResponse why(
            @Parameter(description = "Nome exato, como em /dependencies", example = "org.mongodb:bson")
            @RequestParam(name = "name", required = false) String name) {
        if (name == null || name.isBlank()) {
            throw new MissingParameterException("name");
        }
        return dependencyService.why(name);
    }

    @GetMapping("/lock")
    @Operation(summary = "Peça 5: o que está em execução bate com o lock commitado?")
    public LockReport lock() {
        return dependencyService.lock();
    }
}
