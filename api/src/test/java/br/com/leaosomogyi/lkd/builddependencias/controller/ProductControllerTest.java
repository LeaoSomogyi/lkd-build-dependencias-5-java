package br.com.leaosomogyi.lkd.builddependencias.controller;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.leaosomogyi.lkd.builddependencias.config.WebConfig;
import br.com.leaosomogyi.lkd.builddependencias.dto.ProductRequest;
import br.com.leaosomogyi.lkd.builddependencias.dto.ProductResponse;
import br.com.leaosomogyi.lkd.builddependencias.service.ProductNotFoundException;
import br.com.leaosomogyi.lkd.builddependencias.service.ProductService;
import br.com.leaosomogyi.lkd.builddependencias.web.ApiKeyInterceptor;

/** Contrato HTTP de /api/products com o slice web ({@code @WebMvcTest}) e o service mockado. Igual aos posts anteriores. */
@WebMvcTest({ProductController.class, HealthController.class})
@Import({WebConfig.class, ApiKeyInterceptor.class})
class ProductControllerTest {

    private static final String API_KEY = "lkd-demo-key";
    private static final String ID = "665f1f77bcf86cd799439011";
    private static final String VALID_BODY = """
            {"name":"Teclado","sku":"KB-001","price":199.90,"stock":10}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ProductService productService;

    private static ProductResponse sample() {
        return new ProductResponse(ID, "Teclado", "KB-001", new BigDecimal("199.90"), 10,
                Instant.parse("2026-12-14T12:00:00.123Z"));
    }

    @Test
    void listReturnsTheFullObject() throws Exception {
        when(productService.findAll()).thenReturn(List.of(sample()));

        mvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(ID))
                .andExpect(jsonPath("$[0].sku").value("KB-001"))
                .andExpect(jsonPath("$[0].stock").value(10))
                .andExpect(jsonPath("$[0].createdAt").value("2026-12-14T12:00:00.123Z"));
    }

    @Test
    void getReturnsTheExpectedJsonShape() throws Exception {
        when(productService.findById(ID)).thenReturn(sample());

        mvc.perform(get("/api/products/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"price\":199.90")))
                .andExpect(jsonPath("$.id").value(ID))
                .andExpect(jsonPath("$.name").value("Teclado"))
                .andExpect(jsonPath("$.sku").value("KB-001"))
                .andExpect(jsonPath("$.stock").value(10))
                .andExpect(jsonPath("$.createdAt").value("2026-12-14T12:00:00.123Z"));
    }

    @Test
    void getUnknownIdReturns404ProblemDetail() throws Exception {
        when(productService.findById(ID)).thenThrow(new ProductNotFoundException(ID));

        mvc.perform(get("/api/products/{id}", ID).header("X-Correlation-Id", "wmt-404"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Product not found"))
                .andExpect(jsonPath("$.detail").value("Product '" + ID + "' was not found."))
                .andExpect(jsonPath("$.type").value("https://tools.ietf.org/html/rfc9110#section-15.5.5"))
                .andExpect(jsonPath("$.instance").value("/api/products/" + ID))
                .andExpect(jsonPath("$.correlationId").value("wmt-404"));
    }

    @Test
    void unsafeCorrelationIdIsReplacedByAUuid() throws Exception {
        when(productService.findById(ID)).thenReturn(sample());

        mvc.perform(get("/api/products/{id}", ID).header("X-Correlation-Id", "bad id\nwith newline"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id",
                        org.hamcrest.Matchers.matchesPattern("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")));
    }

    @Test
    void postWithoutApiKeyReturns401ProblemDetail() throws Exception {
        mvc.perform(post("/api/products")
                        .header("X-Correlation-Id", "no-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Correlation-Id", "no-key"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").value("Missing X-Api-Key header."))
                .andExpect(jsonPath("$.type").value("https://tools.ietf.org/html/rfc9110#section-15.5.2"))
                .andExpect(jsonPath("$.correlationId").value("no-key"));

        verify(productService, never()).create(any(ProductRequest.class));
    }

    @Test
    void postWithoutApiKeyAndInvalidBodyIs401InJava() throws Exception {
        // Diferença intencional da série: o interceptor roda antes do binding. No .NET dá 400.
        mvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void postWithWrongApiKeyReturns401() throws Exception {
        mvc.perform(post("/api/products")
                        .header(ApiKeyInterceptor.HEADER, "wrong-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid X-Api-Key header."));
    }

    @Test
    void postWithApiKeyReturns201WithLocation() throws Exception {
        when(productService.create(any(ProductRequest.class))).thenReturn(sample());

        mvc.perform(post("/api/products")
                        .header(ApiKeyInterceptor.HEADER, API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/products/" + ID)))
                .andExpect(jsonPath("$.id").value(ID));
    }

    @Test
    void postWithInvalidBodyReturns400WithErrors() throws Exception {
        mvc.perform(post("/api/products")
                        .header(ApiKeyInterceptor.HEADER, API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","sku":"","price":0,"stock":-1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://tools.ietf.org/html/rfc9110#section-15.5.1"))
                .andExpect(jsonPath("$.title").value("One or more validation errors occurred."))
                .andExpect(jsonPath("$.detail").value("See the 'errors' field for details."))
                .andExpect(jsonPath("$.errors.name[0]").value("name is required"))
                .andExpect(jsonPath("$.errors.sku[0]").value("sku is required"))
                .andExpect(jsonPath("$.errors.price[0]").value("price must be greater than 0"))
                .andExpect(jsonPath("$.errors.stock[0]").value("stock must be greater than or equal to 0"))
                .andExpect(jsonPath("$.correlationId").exists());

        verify(productService, never()).create(any(ProductRequest.class));
    }

    @Test
    void postWithMissingFieldsReturnsTheRequiredMessages() throws Exception {
        mvc.perform(post("/api/products")
                        .header(ApiKeyInterceptor.HEADER, API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.price[0]").value("price is required"))
                .andExpect(jsonPath("$.errors.stock[0]").value("stock is required"));
    }

    @Test
    void putUnknownIdReturns404() throws Exception {
        when(productService.update(eq(ID), any(ProductRequest.class))).thenThrow(new ProductNotFoundException(ID));

        mvc.perform(put("/api/products/{id}", ID)
                        .header(ApiKeyInterceptor.HEADER, API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteReturns204() throws Exception {
        mvc.perform(delete("/api/products/{id}", ID).header(ApiKeyInterceptor.HEADER, API_KEY))
                .andExpect(status().isNoContent());

        verify(productService).delete(ID);
    }

    @Test
    void deleteUnknownIdReturns404() throws Exception {
        doThrow(new ProductNotFoundException(ID)).when(productService).delete(ID);

        mvc.perform(delete("/api/products/{id}", ID).header(ApiKeyInterceptor.HEADER, API_KEY))
                .andExpect(status().isNotFound());
    }

    @Test
    void unexpectedExceptionIs500WithoutLeakingDetails() throws Exception {
        when(productService.findAll()).thenThrow(new IllegalStateException("segredo interno"));

        mvc.perform(get("/api/products"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.type").value("https://tools.ietf.org/html/rfc9110#section-15.6.1"))
                .andExpect(jsonPath("$.correlationId").exists());
    }

    @Test
    void healthReturnsUpAndTheStack() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.stack").value("spring-boot-4"));
    }
}
