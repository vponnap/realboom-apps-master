package com.rider.admin.shared.persistence;

import org.bson.Document;
import com.rider.admin.shared.money.CurrencyStamped;
import com.rider.admin.shared.money.MoneyProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * MongoDB {@link DocumentStore} (rider.admin.persistence.type=mongo, the default) -- the original
 * MongoTemplate behaviour: @Document collections, @EnableMongoAuditing dates, ObjectId ids.
 */
@Component
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MongoDocumentStore implements DocumentStore {

    private final MongoTemplate mongoTemplate;
    private final MoneyProperties money;

    public MongoDocumentStore(MongoTemplate mongoTemplate, MoneyProperties money) {
        this.mongoTemplate = mongoTemplate;
        this.money = money;
    }

    @Override
    public <T> T save(T entity) {
        if (entity instanceof CurrencyStamped stamped) {
            stamped.fillCurrencies(money.getCurrency());
        }
        return mongoTemplate.save(entity);
    }

    @Override
    public <T> Optional<T> findById(Class<T> type, String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(mongoTemplate.findById(id, type));
    }

    @Override
    public <T> List<T> find(Class<T> type, DocQuery query, Sort sort, int limit, long offset) {
        Query q = query(query);
        if (sort != null && sort.isSorted()) {
            q.with(sort);
        }
        if (limit > 0) {
            q.skip(Math.max(0, offset)).limit(limit);
        }
        return mongoTemplate.find(q, type);
    }

    @Override
    public <T> Page<T> page(Class<T> type, DocQuery query, Pageable pageable) {
        long total = mongoTemplate.count(query(query), type);
        Query q = query(query).with(pageable);
        return new PageImpl<>(mongoTemplate.find(q, type), pageable, total);
    }

    @Override
    public long count(Class<?> type, DocQuery query) {
        return mongoTemplate.count(query(query), type);
    }

    @Override
    public long update(Class<?> type, DocQuery query, Map<String, Object> fields) {
        Update update = new Update();
        fields.forEach(update::set);
        return mongoTemplate.updateMulti(query(query), update, type).getModifiedCount();
    }

    @Override
    public long delete(Class<?> type, DocQuery query) {
        return mongoTemplate.remove(query(query), type).getDeletedCount();
    }

    @Override
    public void deleteById(Class<?> type, String id) {
        mongoTemplate.remove(new Query(Criteria.where("id").is(id)), type);
    }

    @Override
    public List<Map.Entry<String, Long>> countBy(Class<?> type, String field, DocQuery query, int limit) {
        List<AggregationOperation> ops = new ArrayList<>();
        Criteria match = criteria(query);
        if (match != null) {
            ops.add(Aggregation.match(match));
        }
        ops.add(Aggregation.group(field).count().as("count"));
        ops.add(Aggregation.sort(Sort.Direction.DESC, "count"));
        if (limit > 0) {
            ops.add(Aggregation.limit(limit));
        }
        List<Map.Entry<String, Long>> out = new ArrayList<>();
        for (Document row : mongoTemplate.aggregate(Aggregation.newAggregation(ops), type, Document.class)) {
            Object key = row.get("_id");
            Number count = (Number) row.get("count");
            out.add(new AbstractMap.SimpleEntry<>(key == null ? null : String.valueOf(key), count == null ? 0L : count.longValue()));
        }
        return out;
    }

    // ── DocQuery -> Criteria ─────────────────────────────────────────────────

    private static Query query(DocQuery query) {
        Criteria criteria = criteria(query);
        return criteria == null ? new Query() : new Query(criteria);
    }

    private static Criteria criteria(DocQuery query) {
        List<Criteria> parts = new ArrayList<>();
        for (DocQuery.Clause c : query.clauses()) {
            parts.add(c.any() != null ? any(c.any()) : clause(c));
        }
        if (parts.isEmpty()) {
            return null;
        }
        return parts.size() == 1 ? parts.get(0) : new Criteria().andOperator(parts);
    }

    private static Criteria any(List<DocQuery> groups) {
        List<Criteria> ors = new ArrayList<>();
        for (DocQuery group : groups) {
            Criteria c = criteria(group);
            ors.add(c == null ? new Criteria() : c);
        }
        return new Criteria().orOperator(ors);
    }

    private static Criteria clause(DocQuery.Clause c) {
        Criteria where = Criteria.where(c.field());
        Object v = c.value();
        return switch (c.op()) {
            case EQ -> where.is(v);
            case NE -> where.ne(v);
            case IN -> where.in((Collection<?>) v);
            case NOT_BLANK -> where.nin(null, "");
            case CONTAINS_IGNORE_CASE -> where.regex(Pattern.quote(String.valueOf(v)), "i");
            case GTE -> where.gte(v);
            case GT -> where.gt(v);
            case LTE -> where.lte(v);
            case LT -> where.lt(v);
        };
    }
}
