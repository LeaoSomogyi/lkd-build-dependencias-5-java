package br.com.leaosomogyi.lkd.builddependencias.build;

import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/**
 * Peça 5: este "teste" é o nosso lock file. Compara as dependências resolvidas NESTE build (o SBOM recém-gerado) com o
 * {@code api/dependencies.lock} commitado e quebra o build se a versão OU o hash de alguma mudou.
 * <p>
 * No .NET não existe nada parecido para escrever: {@code dotnet restore --locked-mode} falha sozinho (NU1004), e ANTES de
 * compilar. Aqui a conferência só acontece na fase de testes, com tudo já baixado, e não cobre plugins nem dependências
 * de teste.
 * <p>
 * Grava SEMPRE {@code api/target/dependencies.lock}: é o arquivo que o CI imprime quando isto falha. Para aceitar a
 * mudança: {@code mvn -B verify -Dlock.update=true}.
 */
class DependencyLockTest {

    private static final Path MODULE = Path.of(System.getProperty("basedir", "")).toAbsolutePath();
    private static final Path CLASSES = MODULE.resolve("target/classes");
    private static final Path COMMITTED = MODULE.resolve("dependencies.lock");
    private static final Path GENERATED = MODULE.resolve("target/dependencies.lock");

    @Test
    void resolvedDependenciesMatchTheCommittedLock() throws IOException {
        Sbom sbom = JsonMapper.builder().build()
                .readValue(Files.readAllBytes(CLASSES.resolve(Sbom.LOCATION)), Sbom.class);
        LockFile resolved = LockFile.from(sbom);
        Files.writeString(GENERATED, resolved.render());

        if (Boolean.getBoolean("lock.update")) {
            Files.writeString(COMMITTED, resolved.render());
            // O jar deste mesmo build ainda vai ser empacotado: ele precisa levar o lock NOVO.
            Path packaged = CLASSES.resolve(LockFile.LOCATION);
            Files.createDirectories(packaged.getParent());
            Files.writeString(packaged, resolved.render());
            return;
        }

        if (!Files.exists(COMMITTED)) {
            fail("api/dependencies.lock não existe. " + howToAccept());
        }
        List<String> changes = LockFile.parse(Files.readString(COMMITTED)).changesTo(resolved);
        if (!changes.isEmpty()) {
            fail("As dependências resolvidas não batem com o api/dependencies.lock:\n  "
                    + String.join("\n  ", changes) + "\n" + howToAccept());
        }
    }

    private static String howToAccept() {
        return "Se a mudança é intencional, rode `mvn -B verify -Dlock.update=true` e commite o api/dependencies.lock "
                + "(o conteúdo novo também está em api/target/dependencies.lock).";
    }
}
