package br.com.leaosomogyi.lkd.builddependencias.dto;

/**
 * {@code GET /health}: {@code {"status":"UP","stack":"spring-boot-4"}} (o k6 usa o {@code stack}
 * no nome do arquivo de resultado).
 */
public record HealthResponse(String status, String stack) {
}
