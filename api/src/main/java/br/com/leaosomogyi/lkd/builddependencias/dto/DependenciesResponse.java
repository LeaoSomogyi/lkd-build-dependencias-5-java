package br.com.leaosomogyi.lkd.builddependencias.dto;

import java.util.List;

import br.com.leaosomogyi.lkd.builddependencias.core.Dependency;

/** {@code GET /api/build/dependencies}. {@code total} e {@code direct} não mudam com o {@code limit}: ele corta só {@code items}. */
public record DependenciesResponse(int total, int direct, List<Dependency> items) {
}
