package br.com.leaosomogyi.lkd.builddependencias.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;

import br.com.leaosomogyi.lkd.builddependencias.build.LockFile;
import br.com.leaosomogyi.lkd.builddependencias.build.Sbom;
import br.com.leaosomogyi.lkd.builddependencias.build.SbomTest;
import br.com.leaosomogyi.lkd.builddependencias.core.Drift;

/** Sem Spring: o que o app responde quando o lock foi adulterado, e os limites. */
class DependencyServiceTest {

    private final Sbom sbom = SbomTest.sample();

    @Test
    void lockInSync() {
        var report = new DependencyService(sbom, LockFile.from(sbom)).lock();

        assertThat(report.inSync()).isTrue();
        assertThat(report.locked()).isEqualTo(2);
        assertThat(report.resolved()).isEqualTo(2);
        assertThat(report.drift()).isEmpty();
    }

    @Test
    void tamperedLockIsReportedAsDrift() {
        LockFile tampered = LockFile.parse("org.mongodb:bson:5.0 sha256:bbbb\norg.web:starter:2.0 sha256:aaaa\n");

        var report = new DependencyService(sbom, tampered).lock();

        assertThat(report.inSync()).isFalse();
        assertThat(report.drift()).containsExactly(new Drift("org.mongodb:bson", "5.0", "5.1"));
    }

    @Test
    void withoutALockEverythingIsDrift() {
        var report = new DependencyService(sbom, LockFile.empty()).lock();

        assertThat(report.inSync()).isFalse();
        assertThat(report.locked()).isZero();
        assertThat(report.drift()).containsExactly(
                new Drift("org.mongodb:bson", null, "5.1"), new Drift("org.web:starter", null, "2.0"));
    }

    @Test
    void ownModuleIsANodeButNotAnItem() {
        DependencyService service = new DependencyService(sbom, LockFile.empty());

        assertThat(service.list(null).total()).isEqualTo(2);
        assertThat(service.list(null).direct()).isEqualTo(1);
        assertThatExceptionOfType(DependencyNotFoundException.class).isThrownBy(() -> service.why("br.com.x:core"))
                .withMessage("Dependency 'br.com.x:core' was not found.");
    }

    @Test
    void limitIsClamped() {
        assertThat(DependencyService.clampLimit(null)).isEqualTo(500);
        assertThat(DependencyService.clampLimit(0)).isEqualTo(1);
        assertThat(DependencyService.clampLimit(-1)).isEqualTo(1);
        assertThat(DependencyService.clampLimit(10)).isEqualTo(10);
        assertThat(DependencyService.clampLimit(9999)).isEqualTo(500);
    }
}
