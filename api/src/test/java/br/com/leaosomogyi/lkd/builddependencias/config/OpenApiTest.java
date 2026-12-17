package br.com.leaosomogyi.lkd.builddependencias.config;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import br.com.leaosomogyi.lkd.builddependencias.AbstractApplicationTest;

/**
 * Swagger/OpenAPI. {@code @SpringBootTest} (via {@link AbstractApplicationTest}) porque o slice
 * {@code @WebMvcTest} não carrega as auto-configurações do springdoc (lição do post #1).
 */
class OpenApiTest extends AbstractApplicationTest {

    @Test
    void documentIsPublicAndDescribesTheApi() throws Exception {
        mvc.perform(get("/openapi/v1.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("lkd-build-dependencias-5-java"))
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.info.description",
                        containsString("https://github.com/LeaoSomogyi/lkd-build-dependencias-5-net")))
                .andExpect(jsonPath("$.components.securitySchemes.ApiKey.type").value("apiKey"))
                .andExpect(jsonPath("$.components.securitySchemes.ApiKey.in").value("header"))
                .andExpect(jsonPath("$.components.securitySchemes.ApiKey.name").value("X-Api-Key"))
                .andExpect(jsonPath("$.components.schemas.ProductRequest.properties.name.example").value("Teclado"))
                .andExpect(jsonPath("$.components.schemas.ProductRequest.properties.price.example").value(199.9))
                .andExpect(jsonPath("$.paths['/api/products'].post.responses", hasKey("201")))
                .andExpect(jsonPath("$.paths['/api/products'].post.responses", not(hasKey("200"))))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].delete.responses", hasKey("204")));
    }

    @Test
    void buildRoutesAreDocumentedWithoutAuth() throws Exception {
        for (String path : new String[] {"/api/build/info", "/api/build/dependencies", "/api/build/dependencies/why",
                "/api/build/lock"}) {
            mvc.perform(get("/openapi/v1.json"))
                    .andExpect(jsonPath("$.paths['" + path + "'].get.tags[0]").value("Build"))
                    .andExpect(jsonPath("$.paths['" + path + "'].get.security").doesNotExist());
        }
        // A rota do SBOM é do Actuator: o springdoc só a mostraria com show-actuator (desligado de propósito).
        mvc.perform(get("/openapi/v1.json"))
                .andExpect(jsonPath("$.paths['/api/build/sbom/{id}']").doesNotExist());
    }

    @Test
    void onlyWriteOperationsRequireTheApiKey() throws Exception {
        mvc.perform(get("/openapi/v1.json"))
                .andExpect(jsonPath("$.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products'].post.security[0]", hasKey("ApiKey")))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put.security[0]", hasKey("ApiKey")))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].delete.security[0]", hasKey("ApiKey")))
                .andExpect(jsonPath("$.paths['/api/products'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/health'].get.security").doesNotExist());
    }

    @Test
    void swaggerRedirectsToTheUi() throws Exception {
        mvc.perform(get("/swagger"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
    }
}
