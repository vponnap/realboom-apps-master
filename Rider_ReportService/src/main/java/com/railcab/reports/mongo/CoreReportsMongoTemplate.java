package com.railcab.reports.mongo;

import com.mongodb.MongoException;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.exceptions.DatabaseException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Generic MongoDB helper template for performing CRUD and query operations
 * across multiple collections in the Reports module.
 *
 * <p>
 * This class acts as a wrapper around Spring's {@link MongoTemplate} and
 * provides:
 * <ul>
 * <li>Standardized exception handling</li>
 * <li>Optional Redis caching hooks (currently commented)</li>
 * <li>Utility methods for querying, saving, updating, deleting</li>
 * <li>Support for dynamic collection names</li>
 * </ul>
 *
 * <p>
 * All exceptions are wrapped in {@link DatabaseException} to provide consistent
 * error messages to higher layers.
 * </p>
 *
 * @param <T> The MongoDB document/entity type.
 */
@Service
@Lazy
@Slf4j
public class CoreReportsMongoTemplate<T> {

//	@Autowired
//	private MongoTemplate switchMongoTemplate;

    private final MongoTemplate primaryMongoTemplate;
    private final MongoTemplate secondaryMongoTemplate;

    public CoreReportsMongoTemplate(@Qualifier("mongoTemplate") MongoTemplate primaryMongoTemplate,
                                    @Qualifier("secondaryMongoTemplate") ObjectProvider<MongoTemplate> secondaryMongoTemplateProvider) {
        this.primaryMongoTemplate = primaryMongoTemplate;
        this.secondaryMongoTemplate = secondaryMongoTemplateProvider.getIfAvailable();
    }

    /**
     * Fetches all documents of the specified entity class.
     *
     * <p>
     * Used for non-paginated retrieval of entire collections such as
     * SystemConfiguration, ReportsConfiguration, CustomFieldConfig, etc.
     * </p>
     *
     * @param entityClass the entity type to fetch
     * @return list of all matching documents (may be empty)
     */
    public List<T> findAll(Class<T> entityClass) {
        log.info(ReportsConstants.LOG_FETCH_ENTITIES, entityClass.getSimpleName());
        List<T> all = readTemplate().findAll(entityClass);
        log.info(ReportsConstants.LOG_FETCHED_RECORDS, all.size());
        return all;
    }

    /**
     * Executes a query on a specific collection and maps results to the given type.
     *
     * @param query          the MongoDB query criteria
     * @param instance       the target entity class
     * @param collectionName name of the MongoDB collection
     * @return list of matching records
     * @throws IllegalArgumentException if query or instance is null
     */
    public <T> List<T> find(Query query, Class<T> instance, String collectionName) {

        if (query == null || instance == null) {
            throw new IllegalArgumentException(ReportsConstants.QUERY_MUST_NOT_BE_NULL);
        }
        return readTemplate().find(query, instance, collectionName);
    }

    /**
     * Counts the number of records matching a query in a specific collection.
     *
     * @param query          MongoDB query
     * @param instance       target entity type
     * @param collectionName source collection
     * @return total count of matching records
     */
    public long count(Query query, Class<T> instance, String collectionName) {

        return readTemplate().count(query, instance, collectionName);
    }

    /**
     * Inserts or updates a document in MongoDB (MongoDB save = upsert).
     *
     * <p>
     * Includes detailed exception handling for network failures, Mongo exceptions,
     * and general DB failures.
     * </p>
     *
     * @param entity the document to persist
     * @return saved entity
     * @throws DatabaseException if any DB failure occurs
     */
    public T create(T entity) {
        try {
            log.debug(ReportsConstants.LOG_DB_SIMULATE_DELAY_CREATE);
            return writeTemplate().save(entity);
        } catch (DataAccessResourceFailureException e) {
            log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
        } catch (MongoException e) {
            log.error(ReportsConstants.LOG_DB_MONGO_ERROR, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_MONGO_SAVE_FAILED, e);
        } catch (DataAccessException e) {
            log.error(ReportsConstants.LOG_DB_GENERAL_ACCESS_ERROR, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_DB_ACCESS_FAILED, e);
        }
    }

    /**
     * Retrieves a single record based on the provided query.
     *
     * @param query       MongoDB query
     * @param entityClass target class
     * @return matching entity or null if no record is found
     * @throws DatabaseException for connectivity or Mongo errors
     */
    public T findOne(Query query, Class<T> entityClass) {
        try {
            T record = readTemplate().findOne(query, entityClass);
            return record;
        } catch (DataAccessResourceFailureException e) {
            log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
        } catch (MongoException e) {
            log.error(ReportsConstants.LOG_DB_MONGO_EXCEPTION, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_FIND_OPERATION_FAILED, e);
        } catch (DataAccessException e) {
            log.error(ReportsConstants.LOG_DB_GENERAL_FIND_ERROR, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_FIND_UNEXPECTED, e);
        }
    }

    /**
     * Updates an entity using findAndReplace based on the given query.
     *
     * <p>
     * This operation replaces the entire document except for the _id field.
     * </p>
     *
     * @param query  MongoDB selection criteria
     * @param entity replacement object
     * @return updated entity
     * @throws DatabaseException if update fails
     */
    public T updateEntity(Query query, T entity) {
        try {
            return writeTemplate().findAndReplace(query, entity);
        } catch (DataAccessResourceFailureException e) {
            log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
        } catch (DataAccessException e) {
            throw new DatabaseException(ReportsConstants.ERR_UPDATE_QUERY_FAILED, e);
        } catch (MongoException e) {
            log.error(ReportsConstants.LOG_DB_MONGO_EXCEPTION, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_UPDATE_FAILED, e);
        }
    }

    /**
     * Saves an entity (insert or update).
     *
     * <p>
     * Behavior is identical to MongoDB upsert. Logs additional debug information.
     * </p>
     *
     * @param entity entity to update
     * @return updated entity
     * @throws DatabaseException if operation fails
     */
    public T update(T entity) {
        try {
            log.debug(ReportsConstants.LOG_DB_SIMULATE_DELAY_UPDATE, entity);
            return writeTemplate().save(entity);
        } catch (DataAccessResourceFailureException e) {
            log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
        } catch (DataAccessException e) {
            throw new DatabaseException(ReportsConstants.ERR_UPDATE_QUERY_FAILED, e);
        } catch (MongoException e) {
            log.error(ReportsConstants.LOG_DB_MONGO_EXCEPTION, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_UPDATE_FAILED, e);
        }
    }

    /**
     * Deletes a record based on ID using a query.
     *
     * @param query       query containing the ID filter
     * @param id          identifier of the document
     * @param entityClass target collection/entity type
     * @throws DatabaseException if deletion fails
     */
    public void deleteById(Query query, String id, Class<T> entityClass) {
        try {
            writeTemplate().remove(query, entityClass);
        } catch (DataAccessResourceFailureException e) {
            log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
        } catch (MongoException e) {
            log.error(ReportsConstants.LOG_DB_MONGO_EXCEPTION, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_FIND_OPERATION_FAILED, e);
        } catch (DataAccessException e) {
            throw new DatabaseException(ReportsConstants.ERR_DELETE_FAILED, e);
        }
    }

    /**
     * Runs a query on the default collection inferred from the entity class.
     *
     * <p>
     * This method is @Cacheable-ready (annotations commented due to Redis setup).
     * </p>
     *
     * @param query       MongoDB query
     * @param entityClass entity type to map results
     * @return list of fetched records
     * @throws DatabaseException if Mongo or connection errors occur
     */
    @Cacheable(value = "#root.target.getCacheName(#entityClass)", key = "T(com.railcab.reports.tenant.TenantContext).requireTenantId() + '_' + #entityClass.getSimpleName() + '_' + #query.toString()")
    public List<T> find(Query query, Class<T> entityClass) {
        try {
            return readTemplate().find(query, entityClass);
        } catch (DataAccessResourceFailureException e) {
            log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
        } catch (MongoException e) {
            log.error(ReportsConstants.LOG_DB_MONGO_EXCEPTION, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_FIND_OPERATION_FAILED, e);
        } catch (DataAccessException e) {
            log.error(ReportsConstants.LOG_DB_GENERAL_FIND_ERROR, e.getMessage(), e);
            throw new DatabaseException(ReportsConstants.ERR_FIND_UNEXPECTED, e);
        }
    }

    /**
     * Clears Redis cache entries for the given entity type.
     *
     * <p>
     * Note: Actual eviction annotation is commented out until Redis integration is
     * finalized.
     * </p>
     *
     * @param entityClass the class whose cache must be cleared
     */
    public void clearAllCache(Class<T> entityClass) {
        log.warn(ReportsConstants.LOG_REDIS_CACHE_CLEARED, entityClass.getSimpleName());
    }

    /**
     * Derives a cache name based on entity class or instance name.
     *
     * <p>
     * Example: SystemConfiguration -> "SystemConfigurationCache"
     * </p>
     *
     * @param entityOrClass class or object instance
     * @return cache region name
     */
    public String getCacheName(Object entityOrClass) {
        if (entityOrClass instanceof Class<?>) {
            return ((Class<?>) entityOrClass).getSimpleName() + ReportsConstants.CACHE_SUFFIX;
        } else {
            return entityOrClass.getClass().getSimpleName() + ReportsConstants.CACHE_SUFFIX;
        }
    }

    private MongoTemplate readTemplate() {
        return (secondaryMongoTemplate != null) ? secondaryMongoTemplate : primaryMongoTemplate;
    }

    private MongoTemplate writeTemplate() {
        return primaryMongoTemplate;
    }
}
