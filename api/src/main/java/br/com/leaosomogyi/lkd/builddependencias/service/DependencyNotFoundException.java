package br.com.leaosomogyi.lkd.builddependencias.service;

/** O pacote não está em execução (ou é um módulo nosso, que não é item da lista). Vira 404 ProblemDetail. */
public class DependencyNotFoundException extends RuntimeException {

    public DependencyNotFoundException(String name) {
        super("Dependency '" + name + "' was not found.");
    }
}
