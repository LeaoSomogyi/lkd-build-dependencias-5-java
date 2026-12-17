package br.com.leaosomogyi.lkd.builddependencias.repository;

import java.util.List;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import br.com.leaosomogyi.lkd.builddependencias.domain.Product;

/**
 * O repository "de verdade", com {@link MongoTemplate}.
 * <p>
 * Nome explícito ({@code "mongoProductRepository"}): é por ele que os testes trocam este bean por um fake
 * em memória ({@code @TestBean}).
 */
@Repository("mongoProductRepository")
public class MongoProductRepository implements ProductRepository {

    private static final Sort BY_ID = Sort.by(Sort.Direction.ASC, "_id");

    private final MongoTemplate mongoTemplate;

    public MongoProductRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public List<Product> findAll() {
        return mongoTemplate.find(new Query().with(BY_ID), Product.class);
    }

    @Override
    public Optional<Product> findById(String id) {
        if (!isValid(id)) {
            return Optional.empty();
        }
        return Optional.ofNullable(mongoTemplate.findById(id, Product.class));
    }

    @Override
    public Product insert(Product product) {
        return mongoTemplate.insert(product);
    }

    @Override
    public boolean update(Product product) {
        if (!isValid(product.getId()) || !mongoTemplate.exists(byId(product.getId()), Product.class)) {
            return false;
        }
        mongoTemplate.save(product);
        return true;
    }

    @Override
    public boolean deleteById(String id) {
        if (!isValid(id)) {
            return false;
        }
        return mongoTemplate.remove(byId(id), Product.class).getDeletedCount() > 0;
    }

    private static boolean isValid(String id) {
        return id != null && ObjectId.isValid(id);
    }

    /** O mapeador converte o String (24 hex) para ObjectId porque o campo é o {@code @Id}. */
    private static Query byId(String id) {
        return new Query(Criteria.where("id").is(id));
    }
}
