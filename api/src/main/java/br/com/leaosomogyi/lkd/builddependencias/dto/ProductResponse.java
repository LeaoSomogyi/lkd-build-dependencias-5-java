package br.com.leaosomogyi.lkd.builddependencias.dto;

import java.math.BigDecimal;
import java.time.Instant;

import br.com.leaosomogyi.lkd.builddependencias.domain.Product;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Representação JSON de um produto:
 * {@code { "id", "name", "sku", "price", "stock", "createdAt" }}.
 */
public record ProductResponse(
        @Schema(example = "665f1c2e8a1b2c3d4e5f6a7b") String id,
        @Schema(example = "Teclado") String name,
        @Schema(example = "KB-001") String sku,
        @Schema(example = "199.90") BigDecimal price,
        @Schema(example = "10") int stock,
        Instant createdAt) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getSku(), product.getPrice(),
                product.getStock(), product.getCreatedAt());
    }
}
