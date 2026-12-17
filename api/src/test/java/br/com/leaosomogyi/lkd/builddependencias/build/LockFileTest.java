package br.com.leaosomogyi.lkd.builddependencias.build;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** Formato do {@code dependencies.lock} e o texto que explica a mudança. */
class LockFileTest {

    @Test
    void oneSortedLinePerArtifactWithVersionAndHash() {
        String text = LockFile.from(SbomTest.sample()).render();

        assertThat(text).startsWith("# ").endsWith("\n");
        assertThat(text.lines().filter(line -> !line.startsWith("#")).toList())
                .containsExactly("org.mongodb:bson:5.1 sha256:bbbb", "org.web:starter:2.0 sha256:aaaa");
    }

    @Test
    void parseIsTheInverseOfRender() {
        LockFile lock = LockFile.from(SbomTest.sample());

        assertThat(LockFile.parse(lock.render())).isEqualTo(lock);
        assertThat(LockFile.parse(lock.render().replace("\n", "\r\n"))).isEqualTo(lock); // checkout no Windows
        assertThat(lock.versions()).isEqualTo(Map.of("org.mongodb:bson", "5.1", "org.web:starter", "2.0"));
    }

    @Test
    void invalidLineIsRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> LockFile.parse("org.mongodb:bson:5.1"))
                .withMessageContaining("org.mongodb:bson:5.1");
    }

    @Test
    void changesAreReadable() {
        LockFile before = LockFile.parse("""
                a:gone:1 sha256:11
                b:bumped:1 sha256:22
                c:tampered:1 sha256:33
                d:same:1 sha256:44
                """);
        LockFile after = LockFile.parse("""
                b:bumped:2 sha256:2b
                c:tampered:1 sha256:3c
                d:same:1 sha256:44
                e:new:1 sha256:55
                """);

        assertThat(before.changesTo(after)).containsExactly(
                "- a:gone:1",
                "~ b:bumped: 1 -> 2",
                "! c:tampered:1 com a MESMA versão e outro hash: 33 -> 3c",
                "+ e:new:1");
        assertThat(before.changesTo(before)).isEmpty();
    }
}
