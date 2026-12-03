package com.rider.admin.shared.repository;

import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

/** Base for DocumentStore-backed repositories (Mongo or Postgres) -- same method surface as the old MongoBaseRepository. */
@RequiredArgsConstructor
public abstract class DocumentBaseRepository<T> {

    protected final DocumentStore store;

    protected abstract Class<T> entityClass();

    public T save(T entity) {
        return store.save(entity);
    }

    public Optional<T> findById(String id) {
        return store.findById(entityClass(), id);
    }

    public T findByIdOrThrow(String id) {
        return findById(id)
                .orElseThrow(() -> riderException.notFound(entityClass().getSimpleName()));
    }

    public List<T> findAll() {
        return store.find(entityClass(), DocQuery.all());
    }

    public Page<T> findAll(DocQuery query, Pageable pageable) {
        return store.page(entityClass(), query, pageable);
    }

    public Optional<T> findOne(DocQuery query) {
        return store.findOne(entityClass(), query, Sort.unsorted());
    }

    public List<T> find(DocQuery query) {
        return store.find(entityClass(), query);
    }

    public long count(DocQuery query) {
        return store.count(entityClass(), query);
    }

    public void deleteById(String id) {
        store.deleteById(entityClass(), id);
    }

    public boolean existsById(String id) {
        return findById(id).isPresent();
    }
}
