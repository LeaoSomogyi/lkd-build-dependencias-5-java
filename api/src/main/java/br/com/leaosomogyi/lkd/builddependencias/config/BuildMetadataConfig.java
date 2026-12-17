package br.com.leaosomogyi.lkd.builddependencias.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import br.com.leaosomogyi.lkd.builddependencias.build.LockFile;
import br.com.leaosomogyi.lkd.builddependencias.build.Sbom;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lê UMA vez, no startup, os dois arquivos que o build deixou dentro do jar: o SBOM e o lock. São imutáveis enquanto o
 * app roda; reler a cada requisição só custaria.
 */
@Configuration(proxyBeanMethods = false)
public class BuildMetadataConfig {

    private static final Logger log = LoggerFactory.getLogger(BuildMetadataConfig.class);

    @Bean
    public Sbom sbom(JsonMapper jsonMapper) throws IOException {
        ClassPathResource resource = new ClassPathResource(Sbom.LOCATION);
        if (!resource.exists()) {
            throw new IllegalStateException(Sbom.LOCATION + " não está no classpath. Ele é gerado pelo Maven "
                    + "(cyclonedx-maven-plugin): rode mvn verify antes de subir o app pela IDE.");
        }
        try (InputStream in = resource.getInputStream()) {
            return jsonMapper.readValue(in, Sbom.class);
        }
    }

    /** Lock ausente não derruba o app: {@code /api/build/lock} responde {@code inSync: false} e o build é quem reclama. */
    @Bean
    public LockFile lockFile() throws IOException {
        ClassPathResource resource = new ClassPathResource(LockFile.LOCATION);
        if (!resource.exists()) {
            log.warn("{} is missing: every dependency will be reported as drift", LockFile.LOCATION);
            return LockFile.empty();
        }
        return LockFile.parse(resource.getContentAsString(StandardCharsets.UTF_8));
    }
}
