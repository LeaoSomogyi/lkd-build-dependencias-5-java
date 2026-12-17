package br.com.leaosomogyi.lkd.builddependencias.core;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Compara o que está em execução com o que foi "travado". Não sabe de onde o lock veio: no Java é o
 * {@code dependencies.lock} feito à mão; no .NET, o {@code packages.lock.json} do NuGet.
 */
public final class LockVerifier {

    private LockVerifier() {
    }

    /**
     * Um pacote que está no lock e NÃO está em execução não é drift: no .NET é o caso normal de um pacote podado ou só
     * de build. O perigo que interessa é o contrário, rodar algo que ninguém aprovou.
     *
     * @param locked   nome → versão, lido do lock
     * @param resolved pacotes de terceiros em execução
     */
    public static LockReport verify(Map<String, String> locked, Collection<Dependency> resolved) {
        List<Drift> drift = resolved.stream()
                .filter(dependency -> !dependency.version().equals(locked.get(dependency.name())))
                .map(dependency -> new Drift(dependency.name(), locked.get(dependency.name()), dependency.version()))
                .sorted(Comparator.comparing(Drift::name))
                .toList();
        return new LockReport(drift.isEmpty(), locked.size(), resolved.size(), drift);
    }
}
