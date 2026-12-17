package br.com.leaosomogyi.lkd.builddependencias.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** {@code GET /api/build/info}: quem é este artefato, de qual commit ele saiu e onde está rodando. */
public record BuildInfoResponse(
        @Schema(example = "lkd-build-dependencias-5-java") String name,
        @Schema(example = "1.0.0") String version,
        @Schema(example = "unknown", description = "SHA passado no build (-Dbuild.commit), ou \"unknown\"") String commit,
        @Schema(example = "spring-boot-4") String stack,
        @Schema(example = "maven") String buildTool,
        @Schema(example = "Java 25") String runtime) {
}
