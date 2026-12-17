package br.com.leaosomogyi.lkd.builddependencias.core;

/**
 * Um pacote do grafo. {@code direct} = existe uma aresta saindo da raiz (alguém escreveu este pacote no
 * {@code pom.xml}); os outros vieram de carona (transitivos).
 * <p>
 * Aqui o {@code name} é {@code group:artifact}; no .NET é o package id.
 */
public record Dependency(String name, String version, boolean direct) {
}
