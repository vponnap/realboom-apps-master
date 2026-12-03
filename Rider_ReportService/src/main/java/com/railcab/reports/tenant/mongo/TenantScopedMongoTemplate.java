package com.railcab.reports.tenant.mongo;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.FindAndReplaceOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;
import com.railcab.reports.tenant.TenantConstants;
import com.railcab.reports.tenant.TenantContext;
import com.railcab.reports.tenant.TenantOwned;

/**
 * The service's own MongoTemplate, narrowed to the organization bound in {@link TenantContext}.
 *
 * <p>For every record type that implements {@link TenantOwned} (or any collection that holds such records) each read,
 * count, existence check, update, delete, find-and-modify and find-and-replace gets an extra criterion
 * {@code ownerTenantId = <current organization>}, and every save or insert stamps the owner (or refuses a record that
 * belongs to another organization). Other types (for example the customer's own data collections reached through
 * separate clients) are untouched.
 *
 * <p>Fail closed: touching an organization-owned type without a bound organization throws
 * {@link com.railcab.reports.tenant.TenantRequiredException}. Sweeping jobs bind each organization in turn
 * ({@code TenantSweeper}); there is no unscoped mode.
 *
 * <p>Calls that cannot be narrowed safely (an {@code aggregate} over an owned collection, whose pipeline cannot be
 * prefixed generically) are refused with {@link UnsupportedOperationException}. {@code TenantScopedMongoTemplateTest}
 * checks by reflection that every public {@code MongoTemplate} method taking a {@code Query} is overridden here, so a
 * driver upgrade that adds a new overload cannot silently bypass the scope.
 */
public class TenantScopedMongoTemplate extends MongoTemplate {

    /** Set while {@link #stamp} looks for a record owned by another organization, so that probe is not itself re-scoped. */
    private static final ThreadLocal<Boolean> OWNERSHIP_CHECK = new ThreadLocal<>();

    private final Set<String> ownedCollections = OwnedCollections.scan();

    public TenantScopedMongoTemplate(MongoDatabaseFactory factory) {
        super(factory);
    }

    // ------------------------------------------------------------------ scope helpers

    private boolean owned(Class<?> type, String collection) {
        if (type != null && TenantOwned.class.isAssignableFrom(type)) {
            return true;
        }
        return collection != null && ownedCollections.contains(collection);
    }

    private boolean owned(Class<?> type) {
        if (type == null) {
            return false;
        }
        return TenantOwned.class.isAssignableFrom(type) || ownedCollections.contains(getCollectionName(type));
    }

    private Query scoped(Query query, boolean ownedType) {
        if (!ownedType) {
            return query;
        }
        if (Boolean.TRUE.equals(OWNERSHIP_CHECK.get())) {
            return query;
        }
        String tenantId = TenantContext.requireTenantId();
        Query base = query == null ? new Query() : query;
        // Idempotent: MongoTemplate's two-argument overloads delegate to the three-argument ones (also overridden here),
        // so the same Query object can arrive twice; adding the criterion again makes Spring Data refuse the query.
        Object existing = base.getQueryObject().get(TenantConstants.FIELD_OWNER_TENANT_ID);
        if (existing != null) {
            if (!tenantId.equals(existing)) {
                throw new IllegalStateException("Query is scoped to another organization");
            }
            return base;
        }
        base.addCriteria(Criteria.where(TenantConstants.FIELD_OWNER_TENANT_ID).is(tenantId));
        return base;
    }

    private Query scoped(Query query, Class<?> type) {
        return scoped(query, owned(type));
    }

    private Query scoped(Query query, Class<?> type, String collection) {
        return scoped(query, owned(type, collection));
    }

    private Query scopedByCollection(Query query, String collection) {
        return scoped(query, owned(null, collection));
    }

    /** Stamps the owner on a record being written and refuses to overwrite another organization's record. */
    private <T> T stamp(T entity) {
        if (entity instanceof TenantOwned owned) {
            String tenantId = TenantContext.requireTenantId();
            String current = owned.getOwnerTenantId();
            if (current != null && !current.equals(tenantId)) {
                throw new IllegalStateException("Record belongs to another organization");
            }
            owned.setOwnerTenantId(tenantId);
            Object id = idOf(entity);
            if (id != null) {
                Query foreign = new Query(Criteria.where("_id").is(id)
                        .and(TenantConstants.FIELD_OWNER_TENANT_ID).ne(tenantId));
                boolean foreignRecord;
                OWNERSHIP_CHECK.set(Boolean.TRUE);
                try {
                    foreignRecord = super.exists(foreign, entity.getClass());
                } finally {
                    OWNERSHIP_CHECK.remove();
                }
                if (foreignRecord) {
                    throw new IllegalStateException("Record belongs to another organization");
                }
            }
        }
        return entity;
    }

    private void stampUpdate(UpdateDefinition update) {
        if (update instanceof org.springframework.data.mongodb.core.query.Update plain) {
            plain.set(TenantConstants.FIELD_OWNER_TENANT_ID, TenantContext.requireTenantId());
        } else {
            throw new UnsupportedOperationException("Upsert needs a plain Update to stamp the owner");
        }
    }

    private Object idOf(Object entity) {
        return getConverter().getMappingContext().getRequiredPersistentEntity(entity.getClass())
                .getIdentifierAccessor(entity).getIdentifier();
    }

    private <T> Collection<T> stampAll(Collection<T> entities) {
        entities.forEach(this::stamp);
        return entities;
    }

    // ------------------------------------------------------------------ reads

    @Override
    public <T> List<T> find(Query query, Class<T> entityClass) {
        return super.find(scoped(query, entityClass), entityClass);
    }

    @Override
    public <T> List<T> find(Query query, Class<T> entityClass, String collectionName) {
        return super.find(scoped(query, entityClass, collectionName), entityClass, collectionName);
    }

    @Override
    public <T> T findOne(Query query, Class<T> entityClass) {
        return super.findOne(scoped(query, entityClass), entityClass);
    }

    @Override
    public <T> T findOne(Query query, Class<T> entityClass, String collectionName) {
        return super.findOne(scoped(query, entityClass, collectionName), entityClass, collectionName);
    }

    @Override
    public <T> List<T> findAll(Class<T> entityClass) {
        return owned(entityClass) ? super.find(scoped(new Query(), true), entityClass) : super.findAll(entityClass);
    }

    @Override
    public <T> List<T> findAll(Class<T> entityClass, String collectionName) {
        return owned(entityClass, collectionName)
                ? super.find(scoped(new Query(), true), entityClass, collectionName)
                : super.findAll(entityClass, collectionName);
    }

    @Override
    public <T> T findById(Object id, Class<T> entityClass) {
        return owned(entityClass)
                ? super.findOne(scoped(new Query(Criteria.where("_id").is(id)), true), entityClass)
                : super.findById(id, entityClass);
    }

    @Override
    public <T> T findById(Object id, Class<T> entityClass, String collectionName) {
        return owned(entityClass, collectionName)
                ? super.findOne(scoped(new Query(Criteria.where("_id").is(id)), true), entityClass, collectionName)
                : super.findById(id, entityClass, collectionName);
    }

    @Override
    public boolean exists(Query query, Class<?> entityClass) {
        return super.exists(scoped(query, entityClass), entityClass);
    }

    @Override
    public boolean exists(Query query, String collectionName) {
        return super.exists(scopedByCollection(query, collectionName), collectionName);
    }

    @Override
    public boolean exists(Query query, Class<?> entityClass, String collectionName) {
        return super.exists(scoped(query, entityClass, collectionName), entityClass, collectionName);
    }

    @Override
    public long count(Query query, Class<?> entityClass) {
        return super.count(scoped(query, entityClass), entityClass);
    }

    @Override
    public long count(Query query, String collectionName) {
        return super.count(scopedByCollection(query, collectionName), collectionName);
    }

    @Override
    public long count(Query query, Class<?> entityClass, String collectionName) {
        return super.count(scoped(query, entityClass, collectionName), entityClass, collectionName);
    }

    // ------------------------------------------------------------------ updates and deletes

    @Override
    public UpdateResult updateFirst(Query query, UpdateDefinition update, Class<?> entityClass) {
        return super.updateFirst(scoped(query, entityClass), update, entityClass);
    }

    @Override
    public UpdateResult updateFirst(Query query, UpdateDefinition update, String collectionName) {
        return super.updateFirst(scopedByCollection(query, collectionName), update, collectionName);
    }

    @Override
    public UpdateResult updateFirst(Query query, UpdateDefinition update, Class<?> entityClass, String collectionName) {
        return super.updateFirst(scoped(query, entityClass, collectionName), update, entityClass, collectionName);
    }

    @Override
    public UpdateResult updateMulti(Query query, UpdateDefinition update, Class<?> entityClass) {
        return super.updateMulti(scoped(query, entityClass), update, entityClass);
    }

    @Override
    public UpdateResult updateMulti(Query query, UpdateDefinition update, String collectionName) {
        return super.updateMulti(scopedByCollection(query, collectionName), update, collectionName);
    }

    @Override
    public UpdateResult updateMulti(Query query, UpdateDefinition update, Class<?> entityClass, String collectionName) {
        return super.updateMulti(scoped(query, entityClass, collectionName), update, entityClass, collectionName);
    }

    @Override
    public UpdateResult upsert(Query query, UpdateDefinition update, Class<?> entityClass) {
        if (owned(entityClass)) {
            stampUpdate(update);
        }
        return super.upsert(scoped(query, entityClass), update, entityClass);
    }

    @Override
    public UpdateResult upsert(Query query, UpdateDefinition update, String collectionName) {
        if (owned(null, collectionName)) {
            stampUpdate(update);
        }
        return super.upsert(scopedByCollection(query, collectionName), update, collectionName);
    }

    @Override
    public UpdateResult upsert(Query query, UpdateDefinition update, Class<?> entityClass, String collectionName) {
        if (owned(entityClass, collectionName)) {
            stampUpdate(update);
        }
        return super.upsert(scoped(query, entityClass, collectionName), update, entityClass, collectionName);
    }

    @Override
    public DeleteResult remove(Query query, Class<?> entityClass) {
        return super.remove(scoped(query, entityClass), entityClass);
    }

    @Override
    public DeleteResult remove(Query query, Class<?> entityClass, String collectionName) {
        return super.remove(scoped(query, entityClass, collectionName), entityClass, collectionName);
    }

    @Override
    public DeleteResult remove(Query query, String collectionName) {
        return super.remove(scopedByCollection(query, collectionName), collectionName);
    }

    @Override
    public DeleteResult remove(Object object) {
        return super.remove(guardOwnerOf(object));
    }

    @Override
    public DeleteResult remove(Object object, String collectionName) {
        return super.remove(guardOwnerOf(object), collectionName);
    }

    private Object guardOwnerOf(Object object) {
        if (object instanceof TenantOwned owned && !TenantContext.requireTenantId().equals(owned.getOwnerTenantId())) {
            throw new IllegalStateException("Record belongs to another organization");
        }
        return object;
    }

    @Override
    public <T> List<T> findAllAndRemove(Query query, Class<T> entityClass) {
        return super.findAllAndRemove(scoped(query, entityClass), entityClass);
    }

    @Override
    public <T> List<T> findAllAndRemove(Query query, String collectionName) {
        return super.findAllAndRemove(scopedByCollection(query, collectionName), collectionName);
    }

    @Override
    public <T> List<T> findAllAndRemove(Query query, Class<T> entityClass, String collectionName) {
        return super.findAllAndRemove(scoped(query, entityClass, collectionName), entityClass, collectionName);
    }

    @Override
    public <T> T findAndRemove(Query query, Class<T> entityClass) {
        return super.findAndRemove(scoped(query, entityClass), entityClass);
    }

    @Override
    public <T> T findAndRemove(Query query, Class<T> entityClass, String collectionName) {
        return super.findAndRemove(scoped(query, entityClass, collectionName), entityClass, collectionName);
    }

    @Override
    public <T> T findAndModify(Query query, UpdateDefinition update, Class<T> entityClass) {
        return super.findAndModify(scoped(query, entityClass), update, entityClass);
    }

    @Override
    public <T> T findAndModify(Query query, UpdateDefinition update, Class<T> entityClass, String collectionName) {
        return super.findAndModify(scoped(query, entityClass, collectionName), update, entityClass, collectionName);
    }

    @Override
    public <T> T findAndModify(Query query, UpdateDefinition update, FindAndModifyOptions options, Class<T> entityClass) {
        return super.findAndModify(scoped(query, entityClass), update, options, entityClass);
    }

    @Override
    public <T> T findAndModify(Query query, UpdateDefinition update, FindAndModifyOptions options, Class<T> entityClass,
            String collectionName) {
        return super.findAndModify(scoped(query, entityClass, collectionName), update, options, entityClass, collectionName);
    }

    @Override
    public <S, T> T findAndReplace(Query query, S replacement, FindAndReplaceOptions options, Class<S> entityType,
            String collectionName, Class<T> resultType) {
        return super.findAndReplace(scoped(query, entityType, collectionName), stamp(replacement), options, entityType,
                collectionName, resultType);
    }

    // ------------------------------------------------------------------ writes

    @Override
    public <T> T save(T objectToSave) {
        return super.save(stamp(objectToSave));
    }

    @Override
    public <T> T save(T objectToSave, String collectionName) {
        return super.save(stamp(objectToSave), collectionName);
    }

    @Override
    public <T> T insert(T objectToSave) {
        return super.insert(stamp(objectToSave));
    }

    @Override
    public <T> T insert(T objectToSave, String collectionName) {
        return super.insert(stamp(objectToSave), collectionName);
    }

    @Override
    public <T> Collection<T> insert(Collection<? extends T> batchToSave, Class<?> entityClass) {
        return super.insert(stampAll(new java.util.ArrayList<T>(batchToSave)), entityClass);
    }

    @Override
    public <T> Collection<T> insert(Collection<? extends T> batchToSave, String collectionName) {
        return super.insert(stampAll(new java.util.ArrayList<T>(batchToSave)), collectionName);
    }

    @Override
    public <T> Collection<T> insertAll(Collection<? extends T> objectsToSave) {
        return super.insertAll(stampAll(new java.util.ArrayList<T>(objectsToSave)));
    }

    // ------------------------------------------------------------------ refused

    @Override
    public <O> org.springframework.data.mongodb.core.aggregation.AggregationResults<O> aggregate(
            org.springframework.data.mongodb.core.aggregation.Aggregation aggregation, Class<?> inputType,
            Class<O> outputType) {
        if (owned(inputType)) {
            throw new UnsupportedOperationException("Aggregations over organization-owned collections are not supported");
        }
        return super.aggregate(aggregation, inputType, outputType);
    }

    @Override
    public <O> org.springframework.data.mongodb.core.aggregation.AggregationResults<O> aggregate(
            org.springframework.data.mongodb.core.aggregation.Aggregation aggregation, String collectionName,
            Class<O> outputType) {
        if (owned(null, collectionName)) {
            throw new UnsupportedOperationException("Aggregations over organization-owned collections are not supported");
        }
        return super.aggregate(aggregation, collectionName, outputType);
    }
}
