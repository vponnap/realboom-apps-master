package com.railcab.reports.setup.systemconfig.controller;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;

import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.datasources.mysql.MySqlConstants;
import com.railcab.reports.datasources.postgres.PostgresConstants;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.factory.DataSourceFactory;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.customfield.dto.CustomFieldExcelUploadResponse;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationService;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * REST controller responsible for managing System Configuration operations such
 * as:
 * <ul>
 * <li>Creating a new system configuration</li>
 * <li>Updating existing configuration</li>
 * <li>Fetching configurations with pagination</li>
 * <li>Retrieving configuration by ID</li>
 * <li>Deleting configuration</li>
 * <li>Fetching product names</li>
 * <li>Testing DB, Storage, and Mail provider connections</li>
 * </ul>
 * <p>
 * This controller acts as the entry point for system configuration management
 * and integrates with {@link SystemConfigurationService} for business logic
 * execution.
 * </p>
 */
@Slf4j
@RestController
@RequestMapping(ReportsConstants.API_SYSTEMCONFIG)
@RequiredArgsConstructor
public class SystemConfigurationController {

	private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
			.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

	private final SystemConfigurationService service;
	private final CustomFieldConfigService customFieldConfigService;
	private final TemplateConfigService templateConfigservice;
	private final ReportsConfigurationService reportConfigservice;

//	private final MongoUtil svc;

	private final DataSourceFactory reportDatabaseFactory;
	private final ArchivalSearchService archivalSearchService;

	/**
	 * Creates a new SystemConfiguration entry.
	 * <p>
	 * Validates the incoming request and ensures the product name is provided. If
	 * validation passes, delegates creation to {@link SystemConfigurationService}.
	 * </p>
	 * 
	 * @param commonRequest wrapper containing request payload as a dynamic object
	 * @return ResponseEntity containing success/failure response with created
	 *         record
	 */
	@PostMapping(ReportsConstants.PATH_CREATE)
	public ResponseEntity<CommonResponseObject> create(@RequestBody CommonRequestObject commonRequest) {

		if (commonRequest == null || commonRequest.getRequestObject() == null) {
			return ApiResponseHelper.badRequest(ReportsConstants.INVALID_REQUEST);
		}
		SystemConfiguration config = RequestMapperUtil.map(commonRequest, SystemConfiguration.class);
		if (config.getProductName() == null || config.getProductName().isBlank()) {
			return ApiResponseHelper.badRequest(ReportsConstants.PRODUCT_NAME_REQUIRED);
		}
		SystemConfiguration created = service.createOrUpdateSystemConfiguration(config, commonRequest.getAction(),
				commonRequest.getUpdEncryptionIndex());
		log.info(ReportsConstants.LOG_SYSTEM_CONFIG_CREATED, created);
		return ApiResponseHelper.created(ReportsConstants.SYSTEM_CONFIG_CREATE_SUCCESS, created);
	}

	/**
	 * Updates an existing SystemConfiguration.
	 * <p>
	 * Requires a valid configuration ID. On success, returns the updated
	 * configuration record.
	 * </p>
	 * 
	 * @param commonRequest request containing updated fields and mandatory ID
	 * @return ResponseEntity containing update result
	 */
	@PostMapping(ReportsConstants.PATH_UPDATE)
	public ResponseEntity<CommonResponseObject> update(@RequestBody CommonRequestObject commonRequest) {
		if (commonRequest == null || commonRequest.getRequestObject() == null) {
			return ApiResponseHelper.badRequest(ReportsConstants.REQUEST_BODY_NULL);
		}
		SystemConfiguration config = RequestMapperUtil.map(commonRequest, SystemConfiguration.class);
		if (config.getId() == null || config.getId().isBlank()) {
			return ApiResponseHelper.badRequest(ReportsConstants.SYSTEM_CONFIG_ID_REQUIRED);
		}
		SystemConfiguration updatedConfig = service.update(config.getId(), config, commonRequest.getAction(),
				commonRequest.getUpdEncryptionIndex());
		log.info(ReportsConstants.LOG_SYSTEM_CONFIG_UPDATED, updatedConfig);
		return ApiResponseHelper.ok(ReportsConstants.SYSTEM_CONFIG_UPDATE_SUCCESS, updatedConfig);
	}

	/**
	 * Retrieves paginated SystemConfiguration records.
	 * <p>
	 * Defaults to page=0 and size=20 when invalid pagination parameters are
	 * provided. Uses {@link Pageable} for pagination.
	 * </p>
	 * 
	 * @param req request containing page and size values
	 * @return paginated list of configurations wrapped in CommonResponseObject
	 */
	@PostMapping(ReportsConstants.PATH_GET_ALL)
	public ResponseEntity<CommonResponseObject> getAll(@RequestBody @Valid CommonRequestObject req) {
		int page = (req.getPage() != null && req.getPage() >= 0) ? req.getPage() : ReportsConstants.DEFAULT_PAGE;
		int size = (req.getSize() != null && req.getSize() > 0 && req.getSize() <= ReportsConstants.MAX_SIZE)
				? req.getSize()
				: ReportsConstants.DEFAULT_SIZE;
		Pageable pageable = PageRequest.of(page, size);
		log.info(ReportsConstants.LOG_SYSTEM_CONFIG_FETCHING_PAGE, page, size);
		Page<SystemConfiguration> configs = service.getAll(pageable);
		return ApiResponseHelper.ok(ReportsConstants.SYSTEM_CONFIG_FETCH_SUCCESS, configs);
	}

	/**
	 * Retrieves a single SystemConfiguration record by ID.
	 * <p>
	 * Returns HTTP 404 when no configuration is found.
	 * </p>
	 * 
	 * @param requestObj request containing the configuration ID
	 * @return matching SystemConfiguration record or error response
	 */
	@PostMapping(ReportsConstants.PATH_INQ)
	public ResponseEntity<CommonResponseObject> getById(@RequestBody @Valid CommonRequestObject requestObj) {
		SystemConfiguration config = RequestMapperUtil.map(requestObj, SystemConfiguration.class);
		String id = config.getId();
		if (id == null || id.isBlank()) {
			return ApiResponseHelper.badRequest(ReportsConstants.SYSTEM_CONFIG_ID_REQUIRED);
		}
		log.debug(ReportsConstants.LOG_SYSTEM_CONFIG_FETCH_BY_ID, id, requestObj.getUpdEncryptionIndex());
		Optional<SystemConfiguration> configOpt = service.getById(id, requestObj.getUpdEncryptionIndex());
		if (configOpt.isEmpty()) {
			return ApiResponseHelper.notFound(ReportsConstants.NO_RECORD_FOUND_WITH_ID + id);
		}
		return ApiResponseHelper.ok(ReportsConstants.SYSTEM_CONFIG_FETCH_SUCCESS, configOpt.get());
	}

	@PostMapping("/search")
	public ResponseEntity<CommonResponseObject> search(@RequestBody CommonRequestObject requestObj) {
		ArchivalSearchRequest payload = RequestMapperUtil.map(requestObj, ArchivalSearchRequest.class);
		payload.setCollectionName(ReportsConstants.COLLECTION_SYSTEM_CONFIG);
		ArchivalSearchResponse response = archivalSearchService.search(payload);
		return ApiResponseHelper.ok("System configuration search completed", response);
	}

	/**
	 * Deletes a SystemConfiguration entry based on ID.
	 * <p>
	 * If the ID is invalid or no record exists, returns appropriate error messages.
	 * </p>
	 * 
	 * @param reqObj request containing the configuration ID to delete
	 * @return deletion status wrapped in CommonResponseObject
	 */
	@PostMapping(ReportsConstants.PATH_DELETE)
	public ResponseEntity<CommonResponseObject> deleteSystemConfig(@RequestBody Map<String, Object> requestBody) {
		// Validate request body
		if (requestBody == null || !requestBody.containsKey("requestObject")) {
			return ApiResponseHelper.badRequest(ReportsConstants.INVALID_REQUEST);
		}
		// Extract inner object safely
		Map<String, Object> innerObject = (Map<String, Object>) requestBody.get("requestObject");
		if (innerObject == null || !innerObject.containsKey("id")) {
			return ApiResponseHelper.badRequest(ReportsConstants.ID_IS_REQUIRED);
		}
		// Extract ID
		String id = (String) innerObject.get("id");

		if (!StringUtils.hasText(id)) {
			return ApiResponseHelper.badRequest(ReportsConstants.ID_IS_REQUIRED);
		}
		// Fetch system configuration
		SystemConfiguration sysconfig = service.getById(id);
		if (sysconfig == null) {
			return ApiResponseHelper.badRequest("System configuration not found");
		}
		String productName = sysconfig.getProductName();
		// Delete custom field config (if exists)
		CustomFieldConfig custConfig = customFieldConfigService.getConfigIfExistsByProductName(productName);
		if (custConfig != null) {
			customFieldConfigService.deleteConfigById(custConfig.getId());
		}
		// Delete template configs (if any)
		List<TemplateConfig> templateConfigs = templateConfigservice.getTemplatesByProductName(productName);

		if (templateConfigs != null && !templateConfigs.isEmpty()) {
			for (TemplateConfig t : templateConfigs) {
				templateConfigservice.deleteById(t.getId());
			}
		}
		// Delete report configuration (if exists)
		ReportsConfiguration reportConfig = reportConfigservice.getConfigByProductName(productName);
		if (reportConfig != null) {
			reportConfigservice.deleteConfigById(reportConfig.getId());
		}
		// Finally delete system configuration
		SystemConfiguration deletedConfig = service.deleteConfigById(id);
		return ApiResponseHelper.ok(ReportsConstants.CUSTOMFIELDCONFIG_DELETE_SUCCESS, deletedConfig);
	}


	@GetMapping(ReportsConstants.PATH_PRODUCTS)
	public ResponseEntity<CommonResponseObject> getAllProductNames() {
		return ApiResponseHelper.ok(ReportsConstants.PRODUCT_NAMES_FETCH_SUCCESS, service.getAllProductNames());
	}

	@GetMapping(ReportsConstants.PATH_FILTERED_PRODUCTS)
	public ResponseEntity<CommonResponseObject> getAllFilteredProductNames() {
		return ApiResponseHelper.ok(ReportsConstants.PRODUCT_NAMES_FETCH_SUCCESS, service.getAllFilteredProductNames());
	}

	@PostMapping(ReportsConstants.PATH_TEST_CONNECTION)
	public ResponseEntity<?> testConnections(@RequestBody CommonRequestObject requestObj) {
		try {
			if (requestObj == null || requestObj.getRequestObject() == null) {
				return ApiResponseHelper.badRequest(ReportsConstants.REQUEST_BODY_NULL);
			}
			log.info(ReportsConstants.LOG_TEST_CONNECTION_REQUEST, requestObj);
			DatabaseConfig databaseConfig = MAPPER.convertValue(requestObj.getRequestObject(), DatabaseConfig.class);
			log.info(ReportsConstants.LOG_PARSED_DATABASE_CONFIG, databaseConfig);
			if (databaseConfig.getDatabaseProvider() == null) {
				return ApiResponseHelper.badRequest(ReportsConstants.DATABASE_PROVIDER_REQUIRED_MSG);
			}
			validateDatabaseConfig(databaseConfig);
			log.info(ReportsConstants.LOG_DATABASE_CONFIG, databaseConfig);
			DatabaseProvidersEnum dbType = databaseConfig.getDatabaseProvider();
			UnifiedDataSourceClient database = reportDatabaseFactory.resolve(dbType);
			CommonResponseObject response = database.TestData(databaseConfig, OperationsEnum.TEST, null,null);

			return ResponseEntity.status(response.getStatusCode()).body(response);
		} catch (CompletionException ex) {
			throw new ServiceOperationException(ReportsConstants.DB_CONNECTION_TEST_FAILED, ex.getCause());
		}
	}

	private void validateDatabaseConfig(DatabaseConfig config) {
		if (config.getDatabaseProvider() == DatabaseProvidersEnum.MONGO) {
			if (config.getDatabaseUri() == null || config.getDatabaseUri().isBlank()) {
				throw new ServiceOperationException(ReportsConstants.ERR_MONGO_URI_REQUIRED);
			}
			log.debug(ReportsConstants.LOG_MONGO_SELECTED_IGNORE_DREMIO);
		} else if (config.getDatabaseProvider() == DatabaseProvidersEnum.DREMIO) {
			if (config.getDremioDatabaseUri() == null || config.getDremioDatabaseUri().isBlank()) {
				throw new ServiceOperationException(ReportsConstants.ERR_DREMIO_URI_REQUIRED);
			}
			if (config.getUsername() == null || config.getPassword() == null) {
				throw new ServiceOperationException(ReportsConstants.ERR_DREMIO_USER_PASS_REQUIRED);
			}
			if (config.getSource() == null || config.getSource().isBlank()) {
				throw new ServiceOperationException(ReportsConstants.ERR_DREMIO_SOURCE_REQUIRED);
			}
			log.debug(ReportsConstants.LOG_DREMIO_SELECTED_IGNORE_MONGO);
			log.debug(ReportsConstants.LOG_DREMIO_SELECTED_IGNORE_MONGO);
		} else if (config.getDatabaseProvider() == DatabaseProvidersEnum.POSTGRES) {
			if (config.getDatabaseUri() == null || config.getDatabaseUri().isBlank()) {
				throw new ServiceOperationException(PostgresConstants.MSG_URL_REQUIRED);
			}
			if (!config.getDatabaseUri().trim().startsWith(PostgresConstants.JDBC_URL_PREFIX)) {
				throw new ServiceOperationException(PostgresConstants.MSG_URL_INVALID);
			}
			if (config.getUsername() == null || config.getUsername().isBlank() || config.getPassword() == null) {
				throw new ServiceOperationException(PostgresConstants.MSG_USER_PASS_REQUIRED);
			}
		} else if (config.getDatabaseProvider() == DatabaseProvidersEnum.MYSQL) {
			if (config.getDatabaseUri() == null || config.getDatabaseUri().isBlank()) {
				throw new ServiceOperationException(MySqlConstants.MSG_URL_REQUIRED);
			}
			if (!config.getDatabaseUri().trim().startsWith(MySqlConstants.JDBC_URL_PREFIX)) {
				throw new ServiceOperationException(MySqlConstants.MSG_URL_INVALID);
			}
			if (config.getUsername() == null || config.getUsername().isBlank() || config.getPassword() == null) {
				throw new ServiceOperationException(MySqlConstants.MSG_USER_PASS_REQUIRED);
			}
		} else {
			throw new ServiceOperationException(
					ReportsConstants.ERR_UNSUPPORTED_DATABASE_PROVIDER + config.getDatabaseProvider());
		}
	}

	@PostMapping(ReportsConstants.PATH_FETCH_DELIVERY_CHANNELS)
	public ResponseEntity<CommonResponseObject> fetchDeliveryChannels(@RequestBody CommonRequestObject reqObj) {
		if (reqObj == null || reqObj.getRequestObject() == null) {
			return ApiResponseHelper.badRequest(ReportsConstants.INVALID_REQUEST);
		}
		SystemConfiguration config = RequestMapperUtil.map(reqObj, SystemConfiguration.class);
		if (config.getProductName() == null || config.getProductName().isBlank()) {
			return ApiResponseHelper.badRequest(ReportsConstants.PRODUCT_NAME_IS_REQUIRED);
		}
		List<String> deliveryChannels = service.fetchDeliveryChannels(config.getProductName());
		if (deliveryChannels == null || deliveryChannels.isEmpty()) {
			return ApiResponseHelper
					.notFound(ReportsConstants.NO_DELIVERY_CHANNELS_FOUND_FOR_PRODUCT + config.getProductName());
		}
		Map<String, Object> responseMap = new HashMap<>();
		responseMap.put(ReportsConstants.DELIVERY_CHANNEL, deliveryChannels);
		return ApiResponseHelper.ok(ReportsConstants.DELIVERY_CHANNELS_FETCHED_SUCCESSFULLY, responseMap);
	}

	@PostMapping(ReportsConstants.PATH_FETCH_STORAGE_CHANNELS)
	public ResponseEntity<CommonResponseObject> fetchStorageChannels(@RequestBody CommonRequestObject reqObj) {
		if (reqObj == null || reqObj.getRequestObject() == null) {
			return ApiResponseHelper.badRequest(ReportsConstants.INVALID_REQUEST);
		}
		SystemConfiguration config = RequestMapperUtil.map(reqObj, SystemConfiguration.class);
		if (config.getProductName() == null || config.getProductName().isBlank()) {
			return ApiResponseHelper.badRequest(ReportsConstants.PRODUCT_NAME_IS_REQUIRED);
		}
		List<String> storageChannels = service.fetchStorageChannels(config.getProductName());
		if (storageChannels == null || storageChannels.isEmpty()) {
			return ApiResponseHelper
					.notFound(ReportsConstants.NO_STORAGE_CHANNELS_FOUND_FOR_PRODUCT + config.getProductName());
		}
		Map<String, Object> responseMap = new HashMap<>();
		responseMap.put(ReportsConstants.STORAGE_CHANNEL, storageChannels);
		return ApiResponseHelper.ok(ReportsConstants.STORAGE_CHANNELS_FETCHED_SUCCESSFULLY, responseMap);
	}

	@PostMapping(ReportsConstants.PATH_VALIDATE_STORAGE_MAIL)
	public CommonResponseObject validateConnection(@RequestBody CommonRequestObject reqObj) {
		if (reqObj == null || reqObj.getRequestObject() == null) {
			return CommonResponseObject.buildResponse(false, ReportsConstants.REQUEST_BODY_NULL, null,
					HttpStatus.BAD_REQUEST.value(), Instant.now());
		}
		ObjectMapper mapper = new ObjectMapper();
		JsonNode node = mapper.valueToTree(reqObj.getRequestObject());
		if (!node.has(ReportsConstants.PROVIDER)) {
			return CommonResponseObject.buildResponse(false, ReportsConstants.MISSING_PROVIDER_FIELD_IN_REQUESTOBJECT,
					null, HttpStatus.BAD_REQUEST.value(), Instant.now());
		}
		String providerType = node.get(ReportsConstants.PROVIDER).asText().toUpperCase();
		Object targetObj = service.mapToProviderClass(providerType, mapper, reqObj.getRequestObject());
		if (targetObj == null) {
			return CommonResponseObject.buildResponse(false, ReportsConstants.UNSUPPORTED_PROVIDER_TYPE + providerType,
					null, HttpStatus.BAD_REQUEST.value(), Instant.now());
		}
		switch (providerType) {
		case ReportsConstants.PROVIDER_SFTP:
		case ReportsConstants.PROVIDER_CLOUD:
			return service.validateStorage((FileStorageInfo) targetObj);
		case ReportsConstants.PROVIDER_MAILGUN:
		case ReportsConstants.PROVIDER_SMTP:
			return service.validateMail((MailConfig) targetObj);
		default:
			return CommonResponseObject.buildResponse(false,
					ReportsConstants.NO_VALIDATION_LOGIC_FOUND_FOR_PROVIDER + providerType, null,
					HttpStatus.BAD_REQUEST.value(), Instant.now());
		}
	}

	@PutMapping(ReportsConstants.PATH_ROLLBACK_SYSTEM)
	public ResponseEntity<CommonResponseObject> rollbackSystemConfig(
			@PathVariable(ReportsConstants.PATHVAR_PRODUCT_NAME) String productName,
			@PathVariable(ReportsConstants.PATHVAR_VERSION) Integer version) {
		try {
			if (productName == null || productName.isBlank()) {
				return ApiResponseHelper.badRequest(ReportsConstants.PRODUCT_NAME_REQUIRED_MSG);
			}
			if (version == null || version <= 0) {
				return ApiResponseHelper.badRequest(ReportsConstants.VERSION_POSITIVE_MSG);
			}
			SystemConfiguration rolledBack = service.rollbackSystemConfig(productName, version);
			return ApiResponseHelper.ok(ReportsConstants.SYSTEM_CONFIG_ROLLBACK_SUCCESS, rolledBack);
		} catch (IllegalArgumentException ex) {
			return ApiResponseHelper.badRequest(ex.getMessage());
		} catch (DataNotFoundException ex) {
			return ApiResponseHelper.notFound(ex.getMessage());
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_SYSTEM_CONFIG_ROLLBACK_ERROR, productName, version, ex);

			return ApiResponseHelper.error(ReportsConstants.SYSTEM_CONFIG_ROLLBACK_FAILED, ex.getMessage());
		}
	}

	@PostMapping(ReportsConstants.PATH_RELOAD_CUSTOMFIELDS)
	public ResponseEntity<CommonResponseObject> reloadCustomFieldCollectionData(
			@RequestBody CommonRequestObject requestObj) throws IOException {
		try {
			if (requestObj == null || requestObj.getRequestObject() == null) {
				return ApiResponseHelper.badRequest(ReportsConstants.REQUEST_BODY_NULL);
			}
			log.info(ReportsConstants.LOG_RELOAD_CUSTOMFIELDS_REQUEST, requestObj);
			DatabaseConfig databaseConfig = RequestMapperUtil.map(requestObj, DatabaseConfig.class);
			log.info(ReportsConstants.LOG_PARSED_DATABASE_CONFIG, databaseConfig);
			DatabaseProvidersEnum dbType = databaseConfig.getDatabaseProvider();
			UnifiedDataSourceClient database = reportDatabaseFactory.resolve(dbType);
			CommonResponseObject collectionsFutureResponse = database.fetchCollectionsData(databaseConfig,
					OperationsEnum.COLLECTIONS);
			MongoDataResponse mongoCollectionsData = MAPPER.convertValue(collectionsFutureResponse.getResponseObject(),
					MongoDataResponse.class);
			FileUploadMetadata collectionFieldMetadata = databaseConfig.getCollectionFieldMetadata();
			CustomFieldExcelUploadResponse customfieldConfig = service.saveFromExcel(collectionFieldMetadata,
					collectionFieldMetadata.getProductName(), 1, databaseConfig, mongoCollectionsData.getCollections());
			return ApiResponseHelper.ok(ReportsConstants.SYSTEM_CONFIG_RELOAD_CUSTOMFIELDS, customfieldConfig);
		} catch (CompletionException ex) {
			throw new ServiceOperationException(ReportsConstants.DB_CONNECTION_TEST_FAILED, ex.getCause());
		}
	}
}
