package br.com.leaosomogyi.lkd.builddependencias.service;

import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.builddependencias.controller.HealthController;
import br.com.leaosomogyi.lkd.builddependencias.dto.BuildInfoResponse;

/**
 * Peça 1: a identidade do build. O {@link BuildProperties} é um bean que o Boot cria sozinho quando existe
 * {@code META-INF/build-info.properties} no classpath, e quem grava esse arquivo é o goal {@code build-info} do
 * {@code spring-boot-maven-plugin} (ver {@code api/pom.xml}).
 * <p>
 * No .NET não há nada a declarar: o SDK grava {@code 1.0.0+<sha>} no {@code AssemblyInformationalVersion}, lendo o
 * {@code .git} sozinho. Aqui o commit é passado de fora ({@code -Dbuild.commit=<sha>}); sem ele, {@code unknown}.
 */
@Service
public class BuildInfoService {

    private final BuildInfoResponse info;

    public BuildInfoService(BuildProperties build) {
        this.info = new BuildInfoResponse(
                build.getName(),
                build.getVersion(),
                build.get("commit"),
                HealthController.STACK,
                "maven",
                "Java " + System.getProperty("java.version"));
    }

    public BuildInfoResponse info() {
        return info;
    }
}
