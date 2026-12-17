package br.com.leaosomogyi.lkd.builddependencias.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.builddependencias.build.LockFile;
import br.com.leaosomogyi.lkd.builddependencias.build.Sbom;
import br.com.leaosomogyi.lkd.builddependencias.core.Dependency;
import br.com.leaosomogyi.lkd.builddependencias.core.DependencyGraph;
import br.com.leaosomogyi.lkd.builddependencias.core.LockReport;
import br.com.leaosomogyi.lkd.builddependencias.core.LockVerifier;
import br.com.leaosomogyi.lkd.builddependencias.dto.DependenciesResponse;
import br.com.leaosomogyi.lkd.builddependencias.dto.WhyResponse;

/**
 * Peças 2, 3 e 5: de que o app é feito, por que cada pacote está aqui e se isso bate com o lock.
 * <p>
 * A lista, os caminhos e o relatório do lock são calculados uma vez, no startup: nada disso muda com o app no ar.
 */
@Service
public class DependencyService {

    public static final int MAX_LIMIT = 500;

    private static final Logger log = LoggerFactory.getLogger(DependencyService.class);

    private final DependencyGraph graph;
    private final List<Dependency> items;
    private final int direct;
    private final LockReport lockReport;

    public DependencyService(Sbom sbom, LockFile lockFile) {
        Set<String> ownModules = sbom.components().stream()
                .filter(sbom::isOwnModule)
                .map(Sbom.Component::coordinates)
                .collect(Collectors.toSet());
        this.graph = sbom.toGraph();
        this.items = graph.dependencies().stream()
                .filter(dependency -> !ownModules.contains(dependency.name()))
                .toList();
        this.direct = (int) items.stream().filter(Dependency::direct).count();
        this.lockReport = LockVerifier.verify(lockFile.versions(), items);
        log.info("Dependencies: total = {}, direct = {}, lock in sync = {}", items.size(), direct, lockReport.inSync());
    }

    /** Padrão 500, sempre ajustado para [1, 500] (fora do intervalo não dá erro). */
    public static int clampLimit(Integer limit) {
        int value = limit != null ? limit : MAX_LIMIT;
        return Math.max(1, Math.min(MAX_LIMIT, value));
    }

    public DependenciesResponse list(Integer limit) {
        List<Dependency> page = items.subList(0, Math.min(clampLimit(limit), items.size()));
        return new DependenciesResponse(items.size(), direct, page);
    }

    /** @throws DependencyNotFoundException para nome desconhecido e também para os módulos deste projeto */
    public WhyResponse why(String name) {
        Dependency dependency = items.stream()
                .filter(item -> item.name().equals(name)) // exato: maiúsculas contam
                .findFirst()
                .orElseThrow(() -> new DependencyNotFoundException(name));
        List<String> path = graph.shortestPath(name);
        if (path.isEmpty()) {
            throw new DependencyNotFoundException(name);
        }
        return new WhyResponse(dependency.name(), dependency.version(), path);
    }

    public LockReport lock() {
        return lockReport;
    }
}
