package br.com.leaosomogyi.lkd.builddependencias.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Os mesmos casos existem no repo .NET ({@code DependencyGraphTests}). */
class DependencyGraphTest {

    /**
     * <pre>
     * app ─> web ─> json ─> core
     *  │      └──> log
     *  └──> db ──> json
     *        └──> app (ciclo)
     * </pre>
     */
    private final DependencyGraph graph = new DependencyGraph("app",
            Map.of("web", "1.0", "db", "2.0", "json", "3.0", "core", "4.0", "log", "5.0", "orphan", "6.0"),
            Map.of("app", List.of("web", "db"),
                    "web", List.of("log", "json"),
                    "db", List.of("json", "app"),
                    "json", List.of("core", "pruned-package")));

    @Test
    void directDependencyHasATwoStepPath() {
        assertThat(graph.shortestPath("web")).containsExactly("app", "web");
    }

    @Test
    void transitiveDependencyGoesThroughItsParents() {
        assertThat(graph.shortestPath("log")).containsExactly("app", "web", "log");
    }

    @Test
    void tieIsBrokenByOrdinalOrder() {
        // json chega por db e por web, com o mesmo tamanho: "db" < "web"
        assertThat(graph.shortestPath("json")).containsExactly("app", "db", "json");
        assertThat(graph.shortestPath("core")).containsExactly("app", "db", "json", "core");
    }

    @Test
    void ordinalOrderPutsUppercaseFirst() {
        DependencyGraph mixedCase = new DependencyGraph("app", Map.of("a", "1", "B", "1", "target", "1"),
                Map.of("app", List.of("a", "B"), "a", List.of("target"), "B", List.of("target")));

        assertThat(mixedCase.shortestPath("target")).containsExactly("app", "B", "target");
        assertThat(mixedCase.dependencies()).extracting(Dependency::name).containsExactly("B", "a", "target");
    }

    @Test
    void shortestPathWinsOverOrdinalOrder() {
        DependencyGraph shortcut = new DependencyGraph("app", Map.of("a", "1", "b", "1", "z", "1", "target", "1"),
                Map.of("app", List.of("a", "z"), "a", List.of("b"), "b", List.of("target"), "z", List.of("target")));

        assertThat(shortcut.shortestPath("target")).containsExactly("app", "z", "target");
    }

    @Test
    void cycleDoesNotHangTheSearch() {
        DependencyGraph cycle = new DependencyGraph("app", Map.of("a", "1", "b", "1", "island", "1"),
                Map.of("app", List.of("a"), "a", List.of("b"), "b", List.of("a", "app")));

        assertThat(cycle.shortestPath("b")).containsExactly("app", "a", "b");
        assertThat(cycle.shortestPath("island")).isEmpty();
    }

    @Test
    void unknownOrUnreachableHasNoPath() {
        assertThat(graph.shortestPath("nope")).isEmpty();
        assertThat(graph.shortestPath("WEB")).isEmpty(); // maiúsculas contam
        assertThat(graph.shortestPath("orphan")).isEmpty();
        assertThat(graph.find("nope")).isEmpty();
    }

    @Test
    void edgeToAnUnknownNodeIsIgnored() {
        assertThat(graph.find("pruned-package")).isEmpty();
        assertThat(graph.shortestPath("pruned-package")).isEmpty();
    }

    @Test
    void dependenciesAreSortedAndKnowWhoIsDirect() {
        assertThat(graph.dependencies()).containsExactly(
                new Dependency("core", "4.0", false),
                new Dependency("db", "2.0", true),
                new Dependency("json", "3.0", false),
                new Dependency("log", "5.0", false),
                new Dependency("orphan", "6.0", false),
                new Dependency("web", "1.0", true));
        assertThat(graph.find("db")).contains(new Dependency("db", "2.0", true));
    }

    @Test
    void theRootIsANodeButNotADependency() {
        assertThat(graph.root()).isEqualTo("app");
        assertThat(graph.shortestPath("app")).containsExactly("app");
        assertThat(graph.find("app")).isEmpty();
    }
}
