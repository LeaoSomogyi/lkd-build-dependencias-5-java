package br.com.leaosomogyi.lkd.builddependencias.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.leaosomogyi.lkd.builddependencias.dto.HealthResponse;

/**
 * Health "simples", para paridade com o repo .NET ({@code GET /health -> {"status":"UP","stack":"spring-boot-4"}}).
 * Neste post o Actuator só expõe o {@code sbom} (ver o {@code application.yml}).
 */
@RestController
public class HealthController {

    public static final String STACK = "spring-boot-4";

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("UP", STACK);
    }
}
