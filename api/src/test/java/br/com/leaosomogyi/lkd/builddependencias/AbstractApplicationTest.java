package br.com.leaosomogyi.lkd.builddependencias;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.leaosomogyi.lkd.builddependencias.repository.InMemoryProductRepository;
import br.com.leaosomogyi.lkd.builddependencias.repository.ProductRepository;

/**
 * Base dos testes com o contexto INTEIRO ({@code @SpringBootTest}): Actuator, springdoc e os arquivos que o Maven gerou
 * em {@code target/classes} (SBOM, {@code build-info.properties} e o lock). Por isso os testes rodam com {@code mvn
 * verify}, e não direto pela IDE num checkout limpo.
 * <p>
 * Sem Mongo no ar: o bean {@code mongoProductRepository} é trocado por um fake em memória com
 * {@code @TestBean} (Spring Framework 6.2+). O driver do Mongo é criado, mas conecta de forma preguiçosa e
 * nunca é usado. Todas as subclasses compartilham a mesma configuração, então o Spring reaproveita UM contexto.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class AbstractApplicationTest {

    @TestBean(name = "mongoProductRepository", methodName = "inMemoryProductRepository")
    protected ProductRepository mongoProductRepository;

    @Autowired
    protected MockMvc mvc;

    static ProductRepository inMemoryProductRepository() {
        return new InMemoryProductRepository();
    }

    protected InMemoryProductRepository repository() {
        return (InMemoryProductRepository) mongoProductRepository;
    }
}
