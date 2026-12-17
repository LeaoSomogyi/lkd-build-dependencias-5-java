package br.com.leaosomogyi.lkd.builddependencias.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.leaosomogyi.lkd.builddependencias.web.ApiKeyInterceptor;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Metadados do documento OpenAPI ({@code /openapi/v1.json}), exibido no Swagger UI ({@code /swagger}).
 * <p>
 * O esquema {@code ApiKey} é só DECLARADO aqui, sem requisito global: quem exige a chave são as
 * operações de escrita, marcadas com {@code @SecurityRequirement} no controller. Quem de fato barra a
 * requisição continua sendo o {@link ApiKeyInterceptor}.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    /** Nome do esquema de segurança referenciado pelo {@code @SecurityRequirement}. */
    public static final String API_KEY_SCHEME = "ApiKey";

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("lkd-build-dependencias-5-java")
                        .version("v1")
                        .description("""
                                Build e dependências no Spring Boot 4 com Maven (BOM curado, SBOM servido pelo Actuator, lock file à mão): \
                                post #5 da série "ASP.NET Core vs Spring Boot". \
                                Mesmo contrato HTTP do repo irmão em .NET (NuGet/MSBuild): \
                                [lkd-build-dependencias-5-net](https://github.com/LeaoSomogyi/lkd-build-dependencias-5-net)."""))
                .components(new Components()
                        .addSecuritySchemes(API_KEY_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name(ApiKeyInterceptor.HEADER)
                                .description("Chave exigida em POST/PUT/DELETE. No Docker Compose: lkd-demo-key.")));
    }
}
