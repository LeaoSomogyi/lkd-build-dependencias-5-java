package br.com.leaosomogyi.lkd.builddependencias.core;

import java.util.List;

/**
 * @param inSync   {@code true} quando {@code drift} está vazio
 * @param locked   quantos pacotes o lock lista
 * @param resolved quantos pacotes estão em execução
 * @param drift    as diferenças, em ordem ordinal de nome
 */
public record LockReport(boolean inSync, int locked, int resolved, List<Drift> drift) {
}
