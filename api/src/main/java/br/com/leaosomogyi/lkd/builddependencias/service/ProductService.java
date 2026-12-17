package br.com.leaosomogyi.lkd.builddependencias.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.builddependencias.domain.Product;
import br.com.leaosomogyi.lkd.builddependencias.dto.ProductRequest;
import br.com.leaosomogyi.lkd.builddependencias.dto.ProductResponse;
import br.com.leaosomogyi.lkd.builddependencias.repository.ProductRepository;

/** Regras do catálogo (as mesmas dos posts anteriores). */
@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    public List<ProductResponse> findAll() {
        return repository.findAll().stream().map(ProductResponse::from).toList();
    }

    /** @throws ProductNotFoundException se não existe (ou o id nem é ObjectId) */
    public ProductResponse findById(String id) {
        return ProductResponse.from(load(id));
    }

    public ProductResponse create(ProductRequest request) {
        // O BSON date guarda milissegundos; truncamos já aqui para a resposta do POST ser igual
        // ao que um GET (Java ou .NET) vai ler depois.
        Product product = new Product(request.name(), request.sku(), request.price(), request.stock(),
                Instant.now().truncatedTo(ChronoUnit.MILLIS));
        Product saved = repository.insert(product);
        log.info("Product created id={} sku={}", saved.getId(), saved.getSku());
        return ProductResponse.from(saved);
    }

    public ProductResponse update(String id, ProductRequest request) {
        Product product = load(id);
        product.setName(request.name());
        product.setSku(request.sku());
        product.setPrice(request.price());
        product.setStock(request.stock());
        if (!repository.update(product)) {
            throw new ProductNotFoundException(id);
        }
        log.info("Product updated id={}", id);
        return ProductResponse.from(product);
    }

    public void delete(String id) {
        if (!repository.deleteById(id)) {
            throw new ProductNotFoundException(id);
        }
        log.info("Product deleted id={}", id);
    }

    private Product load(String id) {
        return repository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }
}
