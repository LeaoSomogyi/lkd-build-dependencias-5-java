package br.com.leaosomogyi.lkd.builddependencias;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;

/** CRUD ponta a ponta (controller, service e o repository em memória). O Mongo de verdade fica para o smoke test. */
class ProductApiTest extends AbstractApplicationTest {

    private static final String KEY = "lkd-demo-key";

    @Test
    void createReadUpdateDelete() throws Exception {
        String created = mvc.perform(post("/api/products").header("X-Api-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Teclado\",\"sku\":\"KB-001\",\"price\":199.90,\"stock\":10}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(created, "$.id");

        mvc.perform(get("/api/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"price\":199.90")));

        mvc.perform(put("/api/products/{id}", id).header("X-Api-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Teclado 2\",\"sku\":\"KB-001\",\"price\":149.90,\"stock\":5}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"price\":149.90")))
                .andExpect(jsonPath("$.name").value("Teclado 2"))
                .andExpect(jsonPath("$.stock").value(5));

        mvc.perform(delete("/api/products/{id}", id).header("X-Api-Key", KEY)).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Product not found"));
    }

    @Test
    void idThatIsNotAnObjectIdIs404() throws Exception {
        mvc.perform(get("/api/products/{id}", "abc"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Product 'abc' was not found."));
    }
}
