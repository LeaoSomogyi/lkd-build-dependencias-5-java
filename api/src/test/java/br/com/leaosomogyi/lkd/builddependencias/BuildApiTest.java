package br.com.leaosomogyi.lkd.builddependencias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;

import br.com.leaosomogyi.lkd.builddependencias.build.LockFile;
import tools.jackson.databind.json.JsonMapper;

/**
 * As rotas {@code /api/build/**} com os arquivos REAIS que este build acabou de gerar. Por isso os testes não fixam
 * quantas dependências existem nem em que versão: isso muda a cada atualização, e quem vigia é o lock.
 */
class BuildApiTest extends AbstractApplicationTest {

    private static final String APP = "lkd-build-dependencias-5-java";
    private static final String CORE = "br.com.leaosomogyi.lkd:lkd-build-core";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @SuppressWarnings("unchecked")
    private Map<String, Object> read(String url) throws Exception {
        String body = mvc.perform(get(url)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JSON.readValue(body, Map.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(String url) throws Exception {
        return (List<Map<String, Object>>) read(url).get("items");
    }

    // --- Peça 1 ---------------------------------------------------------------------------------

    @Test
    void infoIdentifiesTheArtifact() throws Exception {
        Map<String, Object> info = read("/api/build/info");

        assertThat(info.keySet()).containsExactly("name", "version", "commit", "stack", "buildTool", "runtime");
        assertThat(info).containsEntry("name", APP)
                .containsEntry("version", "1.0.0")
                .containsEntry("stack", "spring-boot-4")
                .containsEntry("buildTool", "maven");
        assertThat((String) info.get("commit")).isNotBlank();
        assertThat((String) info.get("runtime")).startsWith("Java ");
    }

    // --- Peça 2 ---------------------------------------------------------------------------------

    @Test
    void dependenciesAreSortedCountedAndOnlyThirdParty() throws Exception {
        Map<String, Object> body = read("/api/build/dependencies");
        List<Map<String, Object>> items = items("/api/build/dependencies");
        List<String> names = items.stream().map(item -> (String) item.get("name")).toList();

        assertThat(body).containsEntry("total", items.size())
                .containsEntry("direct", (int) items.stream().filter(item -> (Boolean) item.get("direct")).count());
        assertThat((Integer) body.get("direct")).isPositive().isLessThan(items.size());
        assertThat(names).isSortedAccordingTo(Comparator.naturalOrder()).doesNotHaveDuplicates();
        assertThat(names).doesNotContain(CORE, APP);
        // O Java empacota o framework: Tomcat, Spring e Jackson estão na lista (no .NET, o ASP.NET Core não está).
        assertThat(names).contains("org.mongodb:bson", "org.springframework:spring-core",
                "org.apache.tomcat.embed:tomcat-embed-core", "tools.jackson.core:jackson-databind");
        // Dependência de teste não vai para o runtime.
        assertThat(names).noneMatch(name -> name.startsWith("org.junit") || name.startsWith("org.mockito"));
    }

    @Test
    void directMeansDeclaredInThePom() throws Exception {
        List<String> direct = items("/api/build/dependencies").stream()
                .filter(item -> (Boolean) item.get("direct"))
                .map(item -> (String) item.get("name"))
                .toList();

        assertThat(direct).containsExactly(
                "org.springdoc:springdoc-openapi-starter-webmvc-ui",
                "org.springframework.boot:spring-boot-starter-actuator",
                "org.springframework.boot:spring-boot-starter-data-mongodb",
                "org.springframework.boot:spring-boot-starter-validation",
                "org.springframework.boot:spring-boot-starter-webmvc");
    }

    @Test
    void limitIsClampedAndCutsOnlyTheItems() throws Exception {
        Map<String, Object> all = read("/api/build/dependencies");

        for (String[] c : new String[][] {{"0", "1"}, {"-5", "1"}, {"1", "1"}, {"3", "3"}}) {
            Map<String, Object> page = read("/api/build/dependencies?limit=" + c[0]);
            assertThat((List<?>) page.get("items")).as("limit=" + c[0]).hasSize(Integer.parseInt(c[1]));
            assertThat(page).containsEntry("total", all.get("total")).containsEntry("direct", all.get("direct"));
        }
        assertThat(read("/api/build/dependencies?limit=9999")).isEqualTo(all);
        assertThat(read("/api/build/dependencies?limit=")).isEqualTo(all); // vazio = não informado
    }

    @Test
    void nonNumericLimitIsTheDefault400() throws Exception {
        mvc.perform(get("/api/build/dependencies").param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.correlationId").exists());
    }

    // --- Peça 3 ---------------------------------------------------------------------------------

    @Test
    void whyDirectDependencyHasTwoSteps() throws Exception {
        Map<String, Object> why = read("/api/build/dependencies/why?name=org.springframework.boot:spring-boot-starter-webmvc");

        assertThat(why.keySet()).containsExactly("name", "version", "path");
        assertThat(why.get("path")).isEqualTo(List.of(APP, "org.springframework.boot:spring-boot-starter-webmvc"));
    }

    @Test
    void whyTransitiveDependencyShowsWhoBroughtIt() throws Exception {
        List<?> path = (List<?>) read("/api/build/dependencies/why?name=org.mongodb:bson").get("path");

        assertThat(path).hasSizeGreaterThanOrEqualTo(3);
        assertThat(path.getFirst()).isEqualTo(APP);
        assertThat(path.get(1)).isEqualTo("org.springframework.boot:spring-boot-starter-data-mongodb");
        assertThat(path.getLast()).isEqualTo("org.mongodb:bson");
    }

    @Test
    void whyWorksForEveryListedDependency() throws Exception {
        for (Map<String, Object> item : items("/api/build/dependencies")) {
            List<?> path = (List<?>) read("/api/build/dependencies/why?name=" + item.get("name")).get("path");
            assertThat(path.size() == 2).as(item.toString()).isEqualTo(item.get("direct"));
        }
    }

    @Test
    void whyUnknownIs404() throws Exception {
        // O core é nó do grafo, mas não é item; e o nome é comparado com maiúsculas e tudo.
        for (String name : new String[] {"nao-existe", CORE, APP, "ORG.MONGODB:BSON"}) {
            mvc.perform(get("/api/build/dependencies/why").param("name", name).header("X-Correlation-Id", "why-404"))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("https://tools.ietf.org/html/rfc9110#section-15.5.5"))
                    .andExpect(jsonPath("$.title").value("Dependency not found"))
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.detail").value("Dependency '" + name + "' was not found."))
                    .andExpect(jsonPath("$.instance").value("/api/build/dependencies/why"))
                    .andExpect(jsonPath("$.correlationId").value("why-404"));
        }
    }

    @Test
    void whyWithoutNameIs400() throws Exception {
        for (String query : new String[] {"", "?name=", "?name=   "}) {
            mvc.perform(get("/api/build/dependencies/why" + query))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.type").value("https://tools.ietf.org/html/rfc9110#section-15.5.1"))
                    .andExpect(jsonPath("$.title").value("Missing parameter"))
                    .andExpect(jsonPath("$.detail").value("Query parameter 'name' is required."))
                    .andExpect(jsonPath("$.correlationId").exists());
        }
    }

    // --- Peça 4 (nenhuma linha de código nosso: é o Actuator) --------------------------------------

    @Test
    @SuppressWarnings("unchecked")
    void sbomHasEveryDependencyInExecution() throws Exception {
        String body = mvc.perform(get("/api/build/sbom/application"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(content().contentTypeCompatibleWith("application/vnd.cyclonedx+json"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, Object> sbom = JSON.readValue(body, Map.class);

        assertThat(sbom).containsEntry("bomFormat", "CycloneDX").containsEntry("specVersion", "1.6");
        Set<String> components = new HashSet<>();
        for (Map<String, Object> component : (List<Map<String, Object>>) sbom.get("components")) {
            components.add(component.get("group") + ":" + component.get("name") + "@" + component.get("version"));
            assertThat((String) component.get("purl")).startsWith("pkg:maven/");
        }
        assertThat(components).contains(CORE + "@1.0.0");
        assertThat(components).containsAll(items("/api/build/dependencies").stream()
                .map(item -> item.get("name") + "@" + item.get("version")).toList());
    }

    @Test
    void unknownSbomIs404() throws Exception {
        mvc.perform(get("/api/build/sbom/outro")).andExpect(status().isNotFound());
    }

    /**
     * Pegadinha: o endpoint se declara {@code application/octet-stream} na negociação (o método devolve um
     * {@code Resource}) e só troca o Content-Type na resposta. Pedir o tipo "certo" no Accept dá 406.
     */
    @Test
    void askingForTheCycloneDxTypeInTheAcceptHeaderIs406() throws Exception {
        mvc.perform(get("/api/build/sbom/application").header("Accept", "application/vnd.cyclonedx+json"))
                .andExpect(status().isNotAcceptable());
    }

    /** Só o {@code sbom} está exposto. Com o base-path em /api/build, expor o {@code info} do Actuator brigaria com a peça 1. */
    @Test
    void noOtherActuatorEndpointIsExposed() throws Exception {
        mvc.perform(get("/api/build/health")).andExpect(status().isNotFound());
        mvc.perform(get("/api/build/env")).andExpect(status().isNotFound());
        mvc.perform(get("/api/build")).andExpect(status().isNotFound()); // discovery desligado
        mvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
    }

    // --- Peça 5 ---------------------------------------------------------------------------------

    @Test
    void whatIsRunningMatchesTheLock() throws Exception {
        assumeTrue(new ClassPathResource(LockFile.LOCATION).exists(),
                "Sem api/dependencies.lock: quem falha (e explica) é o DependencyLockTest");
        assumeFalse(Boolean.getBoolean("lock.update"), "O lock está sendo regravado neste build");

        Map<String, Object> lock = read("/api/build/lock");

        assertThat(lock.keySet()).containsExactly("inSync", "locked", "resolved", "drift");
        assertThat(lock).containsEntry("inSync", true)
                .containsEntry("resolved", read("/api/build/dependencies").get("total"))
                .containsEntry("drift", List.of());
    }
}
