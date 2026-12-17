package br.com.leaosomogyi.lkd.builddependencias.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Os mesmos casos existem no repo .NET ({@code LockVerifierTests}). */
class LockVerifierTest {

    private static final List<Dependency> RUNNING =
            List.of(new Dependency("bson", "5.1", false), new Dependency("web", "2.0", true));

    @Test
    void inSync() {
        LockReport report = LockVerifier.verify(Map.of("bson", "5.1", "web", "2.0"), RUNNING);

        assertThat(report).isEqualTo(new LockReport(true, 2, 2, List.of()));
    }

    @Test
    void differentVersionIsDrift() {
        LockReport report = LockVerifier.verify(Map.of("bson", "5.0", "web", "2.0"), RUNNING);

        assertThat(report.inSync()).isFalse();
        assertThat(report.drift()).containsExactly(new Drift("bson", "5.0", "5.1"));
    }

    @Test
    void missingFromTheLockIsDriftWithNullLockedVersion() {
        LockReport report = LockVerifier.verify(Map.of("web", "2.0"), RUNNING);

        assertThat(report).isEqualTo(new LockReport(false, 1, 2, List.of(new Drift("bson", null, "5.1"))));
    }

    @Test
    void leftoverInTheLockIsNotDrift() {
        LockReport report = LockVerifier.verify(Map.of("bson", "5.1", "web", "2.0", "pruned", "9.9"), RUNNING);

        assertThat(report).isEqualTo(new LockReport(true, 3, 2, List.of()));
    }

    @Test
    void driftIsSortedByName() {
        LockReport report = LockVerifier.verify(Map.of(),
                List.of(new Dependency("z", "1", false), new Dependency("a", "1", false)));

        assertThat(report.drift()).extracting(Drift::name).containsExactly("a", "z");
    }
}
