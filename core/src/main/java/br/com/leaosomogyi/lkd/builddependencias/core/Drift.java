package br.com.leaosomogyi.lkd.builddependencias.core;

/** Um pacote em execução que o lock não conhece ({@code locked == null}) ou conhece com outra versão. */
public record Drift(String name, String locked, String resolved) {
}
