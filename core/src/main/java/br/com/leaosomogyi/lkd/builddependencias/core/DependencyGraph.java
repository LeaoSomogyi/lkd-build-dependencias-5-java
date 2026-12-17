package br.com.leaosomogyi.lkd.builddependencias.core;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Grafo de dependências do app: nós (nome → versão), arestas e raiz. Imutável e sem dependência nenhuma, de
 * propósito: este módulo é a "biblioteca pura" do post (o mesmo papel do {@code Lkd.BuildDependencias.Core} no .NET).
 * <p>
 * De onde vem o grafo: no Java, do SBOM CycloneDX gerado pelo Maven; no .NET, do {@code .deps.json} gerado pelo SDK.
 * <p>
 * "Ordem ordinal" = {@link String#compareTo(String)} (unidades UTF-16), igual ao {@code StringComparer.Ordinal} do
 * .NET: a mesma lista sai na mesma ordem nos dois lados, sem depender do idioma da máquina.
 */
public final class DependencyGraph {

    private final String root;
    private final TreeMap<String, String> versions;
    private final Map<String, TreeSet<String>> edges;
    /** nó → de onde a busca chegou nele ({@code null} só na raiz). Quem não está aqui não é alcançável. */
    private final Map<String, String> cameFrom;

    /**
     * @param root     nome do nó raiz (o próprio app)
     * @param versions todos os nós: nome → versão (com ou sem a raiz)
     * @param edges    nome → nomes de quem ele depende. Aresta de ou para um nó desconhecido é IGNORADA: acontece de
     *                 verdade (pacote podado no .NET, dependência filtrada por escopo no Maven) e não é erro
     */
    public DependencyGraph(String root, Map<String, String> versions, Map<String, ? extends Collection<String>> edges) {
        this.root = root;
        this.versions = new TreeMap<>(versions);
        this.versions.remove(root);
        this.edges = new HashMap<>();
        edges.forEach((from, targets) -> {
            if (isNode(from)) {
                TreeSet<String> known = new TreeSet<>();
                targets.stream().filter(this::isNode).forEach(known::add);
                this.edges.put(from, known);
            }
        });
        this.cameFrom = breadthFirstSearch();
    }

    public String root() {
        return root;
    }

    /** Todos os nós, menos a raiz, em ordem ordinal de nome. */
    public List<Dependency> dependencies() {
        return versions.keySet().stream().map(this::toDependency).toList();
    }

    public Optional<Dependency> find(String name) {
        return versions.containsKey(name) ? Optional.of(toDependency(name)) : Optional.empty();
    }

    /**
     * "Por que este pacote está aqui?": o caminho mais curto da raiz até {@code name}, com as duas pontas.
     * É a versão em código do {@code mvn dependency:tree -Dincludes=...}.
     *
     * @return lista vazia se o nó não existe ou não é alcançável
     */
    public List<String> shortestPath(String name) {
        if (!cameFrom.containsKey(name)) {
            return List.of();
        }
        LinkedList<String> path = new LinkedList<>();
        for (String step = name; step != null; step = cameFrom.get(step)) {
            path.addFirst(step);
        }
        return List.copyOf(path);
    }

    /**
     * Busca em largura (BFS), feita UMA vez: o grafo é imutável. Vizinhos visitados em ordem ordinal: com dois caminhos
     * do mesmo tamanho, ganha sempre o mesmo, e o mesmo do .NET.
     */
    private Map<String, String> breadthFirstSearch() {
        Map<String, String> visited = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        visited.put(root, null);
        queue.add(root);
        while (!queue.isEmpty()) {
            String current = queue.remove();
            for (String next : neighbors(current)) {
                if (!visited.containsKey(next)) { // também é o que protege contra ciclos
                    visited.put(next, current);
                    queue.add(next);
                }
            }
        }
        return visited;
    }

    private Dependency toDependency(String name) {
        return new Dependency(name, versions.get(name), neighbors(root).contains(name));
    }

    private Set<String> neighbors(String name) {
        TreeSet<String> targets = edges.get(name);
        return targets != null ? targets : Set.of();
    }

    private boolean isNode(String name) {
        return root.equals(name) || versions.containsKey(name);
    }
}
