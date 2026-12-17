package br.com.leaosomogyi.lkd.builddependencias.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** {@code GET /api/build/dependencies/why}: o caminho mais curto do app até o pacote. */
public record WhyResponse(
        @Schema(example = "org.mongodb:bson") String name,
        String version,
        @Schema(description = "Começa no app e termina no pacote. Dependência direta: 2 elementos.") List<String> path) {
}
