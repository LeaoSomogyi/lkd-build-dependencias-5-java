package br.com.leaosomogyi.lkd.builddependencias.build;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Peça 5, À MÃO: o {@code dependencies.lock}. O Maven não tem lock file; o NuGet tem (o {@code packages.lock.json}, com
 * {@code dotnet restore --locked-mode}).
 * <p>
 * Uma linha por artefato, em ordem de nome, para o diff do pull request mostrar exatamente o que mudou:
 * <pre>
 * org.mongodb:bson:5.6.1 sha256:0123...
 * </pre>
 * Versão e hash saem do SBOM. Quem cobra que o arquivo commitado está em dia é o {@code DependencyLockTest}.
 */
public record LockFile(SortedMap<String, Entry> entries) {

    /** Dentro do jar (o {@code pom.xml} copia o {@code api/dependencies.lock} para cá). */
    public static final String LOCATION = "META-INF/lkd/dependencies.lock";

    private static final String HASH_PREFIX = "sha256:";

    private static final String HEADER = """
            # Dependencias de runtime deste app, com versao e SHA-256. Gerado a partir do SBOM: nao edite a mao.
            # O DependencyLockTest quebra o build se algo mudar. Para aceitar a mudanca: mvn -B verify -Dlock.update=true
            """;

    public record Entry(String version, String sha256) {

        @Override
        public String toString() {
            return version + " " + HASH_PREFIX + sha256;
        }
    }

    /** O repo ainda não tem lock: tudo o que está em execução aparece como drift, com {@code locked: null}. */
    public static LockFile empty() {
        return new LockFile(new TreeMap<>());
    }

    public static LockFile from(Sbom sbom) {
        SortedMap<String, Entry> entries = new TreeMap<>();
        for (Sbom.Component component : sbom.thirdParty()) {
            String sha256 = component.sha256().orElseThrow(() -> new IllegalStateException(
                    "O SBOM não tem SHA-256 para " + component.coordinates()));
            entries.putIfAbsent(component.coordinates(), new Entry(component.version(), sha256));
        }
        return new LockFile(entries);
    }

    public static LockFile parse(String text) {
        SortedMap<String, Entry> entries = new TreeMap<>();
        for (String line : text.lines().map(String::strip).toList()) {
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\s+");
            int colon = parts[0].lastIndexOf(':'); // a versão é o que vem depois do último ':'
            if (parts.length != 2 || colon <= 0 || !parts[1].startsWith(HASH_PREFIX)) {
                throw new IllegalArgumentException("Linha inválida no dependencies.lock: " + line);
            }
            entries.put(parts[0].substring(0, colon),
                    new Entry(parts[0].substring(colon + 1), parts[1].substring(HASH_PREFIX.length())));
        }
        return new LockFile(entries);
    }

    public String render() {
        StringBuilder text = new StringBuilder(HEADER);
        entries.forEach((name, entry) -> text.append(name).append(':').append(entry).append('\n'));
        return text.toString();
    }

    /** nome → versão, o formato que o {@code LockVerifier} (módulo core) entende. */
    public Map<String, String> versions() {
        Map<String, String> versions = new TreeMap<>();
        entries.forEach((name, entry) -> versions.put(name, entry.version()));
        return versions;
    }

    /** O que muda deste lock para o outro, uma linha por pacote (é a mensagem do teste que quebra o build). */
    public List<String> changesTo(LockFile other) {
        TreeSet<String> names = new TreeSet<>(entries.keySet());
        names.addAll(other.entries.keySet());
        List<String> changes = new ArrayList<>();
        for (String name : names) {
            Entry before = entries.get(name);
            Entry after = other.entries.get(name);
            if (before == null) {
                changes.add("+ " + name + ":" + after.version());
            } else if (after == null) {
                changes.add("- " + name + ":" + before.version());
            } else if (!before.version().equals(after.version())) {
                changes.add("~ " + name + ": " + before.version() + " -> " + after.version());
            } else if (!before.sha256().equals(after.sha256())) {
                changes.add("! " + name + ":" + after.version() + " com a MESMA versão e outro hash: "
                        + before.sha256() + " -> " + after.sha256());
            }
        }
        return changes;
    }
}
