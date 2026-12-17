package br.com.leaosomogyi.lkd.builddependencias.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;

import org.bson.types.ObjectId;

import br.com.leaosomogyi.lkd.builddependencias.domain.Product;

/**
 * Fake em memória que substitui o {@code mongoProductRepository} nos testes {@code @SpringBootTest}.
 * <p>
 * Ordenado por id (ObjectId em hex cresce com o tempo, como o {@code _id} do Mongo).
 */
public class InMemoryProductRepository implements ProductRepository {

    private final ConcurrentSkipListMap<String, Product> store = new ConcurrentSkipListMap<>();

    @Override
    public List<Product> findAll() {
        return new ArrayList<>(store.values());
    }

    @Override
    public Optional<Product> findById(String id) {
        if (id == null || !ObjectId.isValid(id)) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public Product insert(Product product) {
        product.setId(new ObjectId().toHexString());
        store.put(product.getId(), product);
        return product;
    }

    @Override
    public boolean update(Product product) {
        if (product.getId() == null || !store.containsKey(product.getId())) {
            return false;
        }
        store.put(product.getId(), product);
        return true;
    }

    @Override
    public boolean deleteById(String id) {
        return id != null && store.remove(id) != null;
    }

    /** Limpa entre testes que contam itens (o contexto, e portanto o fake, é compartilhado). */
    public void clear() {
        store.clear();
    }
}
