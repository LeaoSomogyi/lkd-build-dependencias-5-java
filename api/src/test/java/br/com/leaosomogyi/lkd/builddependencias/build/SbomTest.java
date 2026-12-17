package br.com.leaosomogyi.lkd.builddependencias.build;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import br.com.leaosomogyi.lkd.builddependencias.core.Dependency;
import br.com.leaosomogyi.lkd.builddependencias.core.DependencyGraph;
import tools.jackson.databind.json.JsonMapper;

/** Um CycloneDX pequeno, no formato que o {@code cyclonedx-maven-plugin} grava. */
public class SbomTest {

    public static final String SAMPLE = """
            {
              "bomFormat": "CycloneDX",
              "specVersion": "1.6",
              "metadata": { "component": { "type": "application", "bom-ref": "pkg:maven/br.com.x/app@1.0.0?type=jar",
                "group": "br.com.x", "name": "app", "version": "1.0.0" } },
              "components": [
                { "bom-ref": "pkg:maven/br.com.x/core@1.0.0?type=jar", "group": "br.com.x", "name": "core", "version": "1.0.0" },
                { "bom-ref": "pkg:maven/org.web/starter@2.0?type=jar", "group": "org.web", "name": "starter", "version": "2.0",
                  "hashes": [ { "alg": "SHA-1", "content": "ffff" }, { "alg": "SHA-256", "content": "aaaa" } ] },
                { "bom-ref": "pkg:maven/org.mongodb/bson@5.1?type=jar", "group": "org.mongodb", "name": "bson", "version": "5.1",
                  "hashes": [ { "alg": "SHA-256", "content": "bbbb" } ] }
              ],
              "dependencies": [
                { "ref": "pkg:maven/br.com.x/app@1.0.0?type=jar",
                  "dependsOn": [ "pkg:maven/br.com.x/core@1.0.0?type=jar", "pkg:maven/org.web/starter@2.0?type=jar" ] },
                { "ref": "pkg:maven/org.web/starter@2.0?type=jar",
                  "dependsOn": [ "pkg:maven/org.mongodb/bson@5.1?type=jar", "pkg:maven/org.ghost/ghost@1?type=jar" ] },
                { "ref": "pkg:maven/org.mongodb/bson@5.1?type=jar" }
              ]
            }
            """;

    public static Sbom sample() {
        return JsonMapper.builder().build().readValue(SAMPLE, Sbom.class);
    }

    @Test
    void becomesAGraphWhoseRootIsTheArtifactName() {
        DependencyGraph graph = sample().toGraph();

        assertThat(graph.root()).isEqualTo("app");
        assertThat(graph.dependencies()).containsExactly(
                new Dependency("br.com.x:core", "1.0.0", true),
                new Dependency("org.mongodb:bson", "5.1", false),
                new Dependency("org.web:starter", "2.0", true));
        assertThat(graph.shortestPath("org.mongodb:bson")).containsExactly("app", "org.web:starter", "org.mongodb:bson");
    }

    @Test
    void ownModulesAreNotThirdParty() {
        assertThat(sample().thirdParty()).extracting(Sbom.Component::coordinates)
                .containsExactly("org.web:starter", "org.mongodb:bson");
    }
}
