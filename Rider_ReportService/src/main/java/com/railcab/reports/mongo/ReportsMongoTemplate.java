package com.railcab.reports.mongo;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Collections;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.bson.Document;
import com.mongodb.MongoException;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.search.ReportsSearchIndexer;
import com.railcab.reports.exceptions.DatabaseException;

import lombok.extern.slf4j.Slf4j;



/**
 * Specialized MongoDB template for the Reports module providing convenience
 * operations, criteria-based queries, and wrapper methods around
 * {@link CoreReportsMongoTemplate}.
 *
 * <p>
 * This class enhances the base {@link CoreReportsMongoTemplate} with:
 * </p>
 *
 * <ul>
 * <li>Criteria-based findOne and findAll operations</li>
 * <li>Convenience methods for update and create operations</li>
 * <li>Explicit SystemConfiguration lookup helpers</li>
 * <li>Unified exception handling via {@link DatabaseException}</li>
 * <li>A Singleton accessor (note: optional, not required for Spring beans)</li>
 * </ul>
 *
 * <p>
 * <strong>Important:</strong> Although a static singleton accessor is present,
 * this bean is managed by Spring as a singleton by default. Using the static
 * instance should be avoided unless absolutely necessary.
 * </p>
 *
 * @param <T> the MongoDB document/entity type used for mapping.
 */
@Service
@Lazy
@Slf4j
public class ReportsMongoTemplate<T> extends CoreReportsMongoTemplate<T> {

	/**
	 * Static reference for optional legacy access.
	 *
	 * <p>
	 * Note: Since this class is already a Spring-managed singleton, direct static
	 * access should generally be avoided.
	 * </p>
	 */
	// Singleton instance of the SwitchMongoTemplate
	private static ReportsMongoTemplate<?> instance = null;

	/**
	 * Default constructor that sets the static instance reference. Invoked by
	 * Spring during bean instantiation.
	 */
	public ReportsMongoTemplate(@Qualifier("mongoTemplate") MongoTemplate primaryMongoTemplate,
			@Qualifier("secondaryMongoTemplate") ObjectProvider<MongoTemplate> secondaryMongoTemplateProvider,
			ReportsSearchIndexer searchIndexer,
			ObjectMapper objectMapper) {
		super(primaryMongoTemplate, secondaryMongoTemplateProvider);
		instance = this;
		this.primaryMongoTemplate = primaryMongoTemplate;
		this.secondaryMongoTemplate = secondaryMongoTemplateProvider.getIfAvailable();
		this.searchIndexer = searchIndexer;
		this.objectMapper = objectMapper;
	}


	/**
	 * Returns the singleton instance constructed by Spring.
	 *
	 * @return the singleton ReportsMongoTemplate instance
	 */
	public static ReportsMongoTemplate<?> getInstance() {
		return instance;
	}

//	@Autowired
//	private MongoTemplate mongoTemplate;

	@Qualifier("mongoTemplate") // PRIMARY
	private final MongoTemplate primaryMongoTemplate;

	@Qualifier("secondaryMongoTemplate") // SECONDARY
	private final MongoTemplate secondaryMongoTemplate;


	/** Publishes what was saved to the search service (the report service keeps no index of its own). */
	private final ReportsSearchIndexer searchIndexer;
	private final ObjectMapper objectMapper;


	/**
	 * Builds a MongoDB query matching a field and value.
	 *
	 * @param fieldName  the document field name
	 * @param fieldValue the expected value for the field
	 * @return a constructed {@link Query} object
	 * @throws DatabaseException when a Mongo, connection, or data access error
	 *                           occurs
	 */
	private Query createQuery(String fieldName, String fieldValue) {
		try {
			return new Query().addCriteria(Criteria.where(fieldName).is(fieldValue));
		} catch (DataAccessResourceFailureException e) {
			log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
		} catch (MongoException e) {
			log.error(ReportsConstants.LOG_MONGO_EXCEPTION, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_MONGO_CREATE_FAILED, e);
		} catch (DataAccessException e) {
			log.error(ReportsConstants.LOG_GENERAL_DB_ERROR, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_UNEXPECTED_DB_ERROR, e);
		}
	}

	/**
	 * Retrieves all documents for a given entity type.
	 *
	 * <p>
	 * This simply delegates to {@link CoreReportsMongoTemplate#findAll(Class)}.
	 * </p>
	 *
	 * @param entityClass target entity class
	 * @return list of all matching documents
	 */
	public List<T> findAllRecords(Class<T> entityClass) {
		return findAll(entityClass);
	}

	/**
	 * Fetches a single document matching the provided criteria.
	 *
	 * @param entityClass the target entity class
	 * @param criteria    the MongoDB criteria object
	 * @return the matching entity or {@code null} if not found
	 * @throws DatabaseException for Mongo or connectivity failures
	 */
	public T findOneWithCriteria(Class<T> entityClass, Criteria criteria) {
		try {
			Query query = new Query(criteria);
			return findOne(query, entityClass);
		} catch (DataAccessResourceFailureException e) {
			log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
		} catch (MongoException e) {
			log.error(ReportsConstants.LOG_MONGO_EXCEPTION, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_MONGO_FIND_FAILED, e);
		} catch (DataAccessException e) {
			log.error(ReportsConstants.LOG_GENERAL_DB_ERROR, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_UNEXPECTED_DB_ERROR, e);
		}
	}

	/**
	 * Fetches all documents matching a criteria-based query.
	 *
	 * @param entityClass the target class
	 * @param criteria    filtering criteria
	 * @return list of matching entities
	 * @throws DatabaseException if the query execution fails
	 */
	public List<T> findAllWithCriteria(Class<T> entityClass, Criteria criteria) {
		try {
			Query query = new Query(criteria);
			return find(query, entityClass);
		} catch (DataAccessResourceFailureException e) {
			log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
		} catch (MongoException e) {
			log.error(ReportsConstants.LOG_MONGO_EXCEPTION, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_MONGO_FIND_FAILED, e);
		} catch (DataAccessException e) {
			log.error(ReportsConstants.LOG_GENERAL_DB_ERROR, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_UNEXPECTED_DB_ERROR, e);
		}
	}

	/**
	 * Updates an entity using MongoDB's upsert behavior.
	 *
	 * <p>
	 * Delegates to {@link CoreReportsMongoTemplate#update(Object)}
	 * </p>
	 *
	 * @param entity      the entity to update
	 * @param entityClass the class type (unused but kept for compatibility)
	 * @return updated entity
	 * @throws DatabaseException on update or connection failure
	 */
	public T updateRecord(T entity, Class<T> entityClass) {
		try {
			T updated = update(entity);

			String id = extractIdFromEntity(updated);
			T fresh = findById(id, entityClass);

			syncToSearch(fresh);

			return updated;

		} catch (Exception e) {
			throw e;
		}
	}

	/**
	 * Updates a document by matching a field + value combination and replacing it
	 * entirely with the provided entity.
	 *
	 * @param fieldName  the match field name
	 * @param fieldValue the match field value
	 * @param entity     the updated entity object
	 * @return updated entity after replacement
	 * @throws DatabaseException if the update fails
	 */
	public T updateTheEntity(String fieldName, String fieldValue, T entity) {
		try {
			Query query = createQuery(fieldName, fieldValue);
			return updateEntity(query, entity);
		} catch (DataAccessResourceFailureException e) {
			log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
		} catch (MongoException e) {
			log.error(ReportsConstants.LOG_MONGO_EXCEPTION, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_MONGO_UPDATE_FAILED, e);
		} catch (DataAccessException e) {
			log.error(ReportsConstants.LOG_GENERAL_DB_ERROR, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_UNEXPECTED_DB_ERROR, e);
		}
	}

	/**
	 * Creates a new record in the database.
	 *
	 * <p>
	 * Delegates to {@link CoreReportsMongoTemplate#create(Object)}.
	 * </p>
	 *
	 * @param entity the document to insert
	 * @return created entity
	 * @throws DatabaseException if Mongo or DB failures occur
	 */
	public T createRecord(T entity) {
		try {
			T saved = create(entity);
			log.info("CREATE TRIGGERED for entity: {}", entity.getClass().getSimpleName());
			syncToSearch(saved);
			return saved;
		} catch (DataAccessResourceFailureException e) {
			log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
		} catch (MongoException e) {
			log.error(ReportsConstants.LOG_MONGO_EXCEPTION, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_MONGO_CREATE_FAILED, e);
		} catch (DataAccessException e) {
			log.error(ReportsConstants.LOG_GENERAL_DB_ERROR, e.getMessage(), e);
			throw new DatabaseException(ReportsConstants.ERR_UNEXPECTED_DB_ERROR, e);
		}
	}

	/**
	 * Fetches a {@link SystemConfiguration} document by productName.
	 *
	 * <p>
	 * This method uses the local {@link MongoTemplate} explicitly, bypassing the
	 * generic parent class API where type inference is easier.
	 * </p>
	 *
	 * @param productName the product identifier
	 * @return matching SystemConfiguration or null if not found
	 * @throws DatabaseException when lookup fails
	 */
	public SystemConfiguration findSystemConfigurationByProductName(String productName) {
		try {
			Query query = new Query(
					Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName));
			return getReadTemplate().findOne(query, SystemConfiguration.class); // uses mongoTemplate from parent
		} catch (Exception e) {
			log.error(
					ReportsConstants.LOG_SYSTEM_CONFIG_FETCH_FAILED,
					productName,
					e.getMessage(),
					e
			);
			throw new DatabaseException(
					ReportsConstants.ERR_SYSTEM_CONFIG_FETCH_FAILED + productName,
					e
			);
		}
	}

	/**
	 * Shorthand alias for {@link #findSystemConfigurationByProductName(String)}.
	 *
	 * @param productName the product identifier
	 * @return matching SystemConfiguration or null
	 */
	public SystemConfiguration findByProductName(String productName) {
		return findSystemConfigurationByProductName(productName);
	}

	public T findById(String id, Class<T> entityClass) {
		try {
			return getReadTemplate().findById(id, entityClass);
		} catch (DataAccessResourceFailureException e) {
			log.error(ReportsConstants.LOG_DB_CONNECTION_FAILED, id, e);
			throw new DatabaseException(ReportsConstants.ERR_DB_UNAVAILABLE, e);
		} catch (MongoException e) {
			log.error(ReportsConstants.LOG_MONGO_EXCEPTION, id, e);
			throw new DatabaseException(ReportsConstants.ERR_MONGO_FIND_FAILED, e);
		} catch (DataAccessException e) {
			log.error(ReportsConstants.LOG_GENERAL_DB_ERROR, id, e);
			throw new DatabaseException(ReportsConstants.ERR_UNEXPECTED_DB_ERROR, e);
		}
	}

	private MongoTemplate getReadTemplate() {
		return (secondaryMongoTemplate != null)
				? secondaryMongoTemplate
				: primaryMongoTemplate;
	}

	private MongoTemplate getWriteTemplate() {
		return primaryMongoTemplate;
	}

	/** Tells the search service about a record that was just written; a failure is logged and never fails the write. */
	private void syncToSearch(Object entity) {
		if (entity == null) {
			return;
		}
		searchIndexer.index(entity);
	}

	private String extractIdFromEntity(Object entity) {
		try {
			Method method = entity.getClass().getMethod("getId");
			Object id = method.invoke(entity);
			return id != null ? id.toString() : null;
		} catch (Exception e) {
			throw new RuntimeException("Failed to extract id from entity", e);
		}
	}

    /**
     * Batch create records
     */
    public List<T> createRecords(
        List<T> entities) {

        try {

            if (
                entities == null ||
                    entities.isEmpty()
            ) {

                return Collections
                    .emptyList();
            }

            Collection<T> inserted =

                getWriteTemplate()

                    .insert(

                        entities,

                        (
                            Class<T>
                            )

                            entities
                                .get(0)
                                .getClass()
                    );

            List<T> saved =
                new ArrayList<>(
                    inserted
                );

            log.info(
                "Batch create triggered. Count : {}",
                saved.size()
            );

            saved.forEach(
                this::syncToSearch
            );

            return saved;

        }

        catch (
            DataAccessResourceFailureException e
        ) {

            log.error(
                ReportsConstants
                    .LOG_DB_CONNECTION_FAILED,

                e.getMessage(),

                e
            );

            throw new DatabaseException(

                ReportsConstants
                    .ERR_DB_UNAVAILABLE,

                e
            );
        }

        catch (
            MongoException e
        ) {

            log.error(

                ReportsConstants
                    .LOG_MONGO_EXCEPTION,

                e.getMessage(),

                e
            );

            throw new DatabaseException(

                ReportsConstants
                    .ERR_MONGO_CREATE_FAILED,

                e
            );
        }

        catch (
            DataAccessException e
        ) {

            log.error(

                ReportsConstants
                    .LOG_GENERAL_DB_ERROR,

                e.getMessage(),

                e
            );

            throw new DatabaseException(

                ReportsConstants
                    .ERR_UNEXPECTED_DB_ERROR,

                e
            );
        }
    }
}
