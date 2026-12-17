package br.com.leaosomogyi.lkd.builddependencias.repository;

import java.util.List;
import java.util.Optional;

import br.com.leaosomogyi.lkd.builddependencias.domain.Product;

/**
 * Repository do catálogo como <b>interface do domínio</b> (mesmas operações do {@code IProductRepository}
 * do repo .NET). Id que não é ObjectId é tratado como inexistente (vazio / {@code false}), sem exceção.
 */
public interface ProductRepository {

    List<Product> findAll();

    Optional<Product> findById(String id);

    Product insert(Product product);

    /** @return {@code false} se o produto não existe. */
    boolean update(Product product);

    /** @return {@code false} se o produto não existe. */
    boolean deleteById(String id);
}
