package com.rider.admin.shared.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Storage for Admin-owned documents (admin users, audit logs, KYC drivers, vendors, vehicles, finance,
 * notifications, support, surge, geo zones...). Two implementations, chosen by
 * {@code rider.admin.persistence.type}:
 * <ul>
 *   <li>{@code mongo} (default) -- {@link MongoDocumentStore}, the original MongoTemplate behaviour</li>
 *   <li>{@code postgres} -- {@link JsonDocumentStore}, jsonb tables in rider_admin (Flyway V1)</li>
 * </ul>
 * Ids are generated when missing and @CreatedDate / @LastModifiedDate are maintained by both.
 */
public interface DocumentStore {

    <T> T save(T entity);

    <T> Optional<T> findById(Class<T> type, String id);

    default <T> List<T> find(Class<T> type, DocQuery query) {
        return find(type, query, Sort.unsorted(), -1, 0);
    }

    /** {@code limit <= 0} means no limit. */
    <T> List<T> find(Class<T> type, DocQuery query, Sort sort, int limit, long offset);

    default <T> Optional<T> findOne(Class<T> type, DocQuery query, Sort sort) {
        return find(type, query, sort, 1, 0).stream().findFirst();
    }

    <T> Page<T> page(Class<T> type, DocQuery query, Pageable pageable);

    long count(Class<?> type, DocQuery query);

    /** Sets {@code fields} on every matching document (Mongo updateMulti / $set). Returns matches updated. */
    long update(Class<?> type, DocQuery query, Map<String, Object> fields);

    long delete(Class<?> type, DocQuery query);

    void deleteById(Class<?> type, String id);

    /** Group-by count on one field, largest first; {@code limit <= 0} means all groups. */
    List<Map.Entry<String, Long>> countBy(Class<?> type, String field, DocQuery query, int limit);
}
