package br.com.leaosomogyi.lkd.builddependencias.build;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import br.com.leaosomogyi.lkd.builddependencias.core.DependencyGraph;

/**
 * O pedaço do SBOM CycloneDX que este app lê de volta. O documento inteiro (licenças, hashes, descrições) é gerado pelo
 * {@code cyclonedx-maven-plugin} no build e servido pelo Actuator; aqui ele vira grafo.
 * <p>
 * No .NET não existe um SBOM pronto para ler: o caminho é o inverso, o {@code .deps.json} vira grafo e o grafo vira SBOM.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Sbom(Metadata metadata, List<Component> components, List<Relation> dependencies) {

    /** Onde o parent do Spring Boot manda o plugin gravar (e onde o Actuator procura). */
    public static final String LOCATION = "META-INF/sbom/application.cdx.json";

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Metadata(Component component) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Component(@JsonProperty("bom-ref") String bomRef, String group, String name, String version,
                            List<Hash> hashes) {

        public String coordinates() {
            return group == null || group.isEmpty() ? name : group + ":" + name;
        }

        public Optional<String> sha256() {
            return hashes == null ? Optional.empty()
                    : hashes.stream().filter(hash -> "SHA-256".equals(hash.alg())).map(Hash::content).findFirst();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Hash(String alg, String content) {
    }

    /** {@code dependencies[]} do CycloneDX: as arestas, por {@code bom-ref}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Relation(String ref, List<String> dependsOn) {
    }

    public Component application() {
        return metadata.component();
    }

    /** Módulo deste projeto (mesmo {@code groupId} do app), como o {@code core}: é nó do grafo, mas não é "dependência". */
    public boolean isOwnModule(Component component) {
        return application().group() != null && application().group().equals(component.group());
    }

    /** Só o que veio de fora. */
    public List<Component> thirdParty() {
        return components.stream().filter(component -> !isOwnModule(component)).toList();
    }

    /** A raiz entra só com o nome do artefato, para {@code path[0]} ser igual ao {@code name} do {@code /api/build/info}. */
    public DependencyGraph toGraph() {
        Map<String, String> nameByRef = new HashMap<>();
        Map<String, String> versions = new HashMap<>();
        nameByRef.put(application().bomRef(), application().name());
        for (Component component : components) {
            nameByRef.put(component.bomRef(), component.coordinates());
            versions.putIfAbsent(component.coordinates(), component.version());
        }

        Map<String, TreeSet<String>> edges = new HashMap<>();
        for (Relation relation : dependencies) {
            String from = nameByRef.get(relation.ref());
            if (from == null || relation.dependsOn() == null) {
                continue;
            }
            TreeSet<String> targets = edges.computeIfAbsent(from, key -> new TreeSet<>());
            relation.dependsOn().stream().map(nameByRef::get).filter(name -> name != null).forEach(targets::add);
        }
        return new DependencyGraph(application().name(), versions, edges);
    }
}
