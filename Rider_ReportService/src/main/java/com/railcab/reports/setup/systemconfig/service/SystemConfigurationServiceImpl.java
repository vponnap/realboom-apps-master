package com.railcab.reports.setup.systemconfig.service;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.customfield.dto.CustomFieldExcelUploadResponse;
import com.railcab.reports.setup.customfield.dto.ExcelParseResult;
import com.railcab.reports.setup.systemconfig.dto.ProductInfoDTO;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.DuplicateConfigException;
import com.railcab.reports.security.exception.InvalidEncryptedPayloadException;
import com.railcab.reports.notification.exception.MailValidationException;
import com.railcab.reports.security.exception.MissingEncryptionIndexException;
import com.railcab.reports.datasources.exception.ProviderMappingException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.security.exception.ResponseEncryptionException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.generation.storage.exception.StorageValidationException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationAlreadyDeletedException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationDeleteException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationRollbackException;
import com.railcab.reports.datasources.exception.UnsupportedProviderException;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.model.CustomFieldConfigHistory;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.generation.storage.file.FileStorageService;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationService;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigServiceHelperImpl;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationHelperServiceImpl;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationHistoryHelper;
import com.railcab.reports.util.security.AESUtil;
import com.railcab.reports.util.ObjectCloner;
import com.railcab.reports.util.security.SecurityContextUtil;
import com.railcab.reports.validation.spec.CompositeValidationSpecification;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.systemconfig.MailConfigPresentSpecification;
import com.railcab.reports.validation.spec.systemconfig.ProviderTypeSpecification;
import com.railcab.reports.validation.spec.systemconfig.SmtpMailConfigRequiredFieldsSpecification;
import com.railcab.reports.validation.spec.systemconfig.StorageConfigPresentSpecification;

import jakarta.annotation.PostConstruct;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SystemConfigurationServiceImpl implements SystemConfigurationService {

	private static final ProviderTypeSpecification PROVIDER_TYPE_SPEC = new ProviderTypeSpecification();
	private static final CompositeValidationSpecification<FileStorageInfo> STORAGE_VALIDATION_SPEC =
			new CompositeValidationSpecification<>(List.of(new StorageConfigPresentSpecification()));
	private static final CompositeValidationSpecification<MailConfig> MAIL_VALIDATION_SPEC =
			new CompositeValidationSpecification<>(List.of(new MailConfigPresentSpecification()));
	private static final CompositeValidationSpecification<MailConfig> SMTP_VALIDATION_SPEC =
			new CompositeValidationSpecification<>(List.of(new SmtpMailConfigRequiredFieldsSpecification()));

	private final SystemConfigurationRepository systemConfigurationRepository;

	private final SystemConfigurationHistoryHelper historyHelper;

	private final ObjectMapper objectMapper;

	private final com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository reportsConfigurationRepository;

	private final SystemConfigurationHelperServiceImpl systemConfigurationHelperServiceImpl;

	private final com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository customFieldConfigRepository;

	private final FileStorageService fileStorageService;

	private final CustomFieldConfigServiceHelperImpl customFieldConfigHelperServiceImpl;

	private final com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository customFieldConfigHistoryRepository;

	private final AESUtil aesUtil;

	private final S3Service s3Service;

	private final ReportRedisService redisService;

	private final ArchivalLookupService archivalLookupService;
	private final ArchivalRetrievalService archivalRetrievalService;
	private final ArchivalCorrectionService archivalCorrectionService;
	private Map<String, ProviderClassMapper> providerClassMappers;
	private Map<StorageCategoryEnum, StorageValidator> storageValidators;
	private Map<MailProvidersEnum, MailValidator> mailValidators;

	@Value("${file.s3.region}")
	private String region;

	@Value("${file.s3.bucket}")
	private String bucketName;

	@Value("${file.s3.access-key}")
	private String accessKey;

	@Value("${file.s3.secret-key}")
	private String secretKey;

	@Value("${file.s3.bucketPath}")
	private String bucketPath;

	@PostConstruct
	void initializeProviderRegistries() {
		providerClassMappers = Map.of(
				ReportsConstants.PROVIDER_SFTP, (mapper, requestObject) -> mapper.convertValue(requestObject, FileStorageInfo.class),
				ReportsConstants.PROVIDER_CLOUD, (mapper, requestObject) -> mapper.convertValue(requestObject, FileStorageInfo.class),
				ReportsConstants.PROVIDER_MAILGUN, (mapper, requestObject) -> mapper.convertValue(requestObject, MailConfig.class),
				ReportsConstants.PROVIDER_SMTP, (mapper, requestObject) -> mapper.convertValue(requestObject, MailConfig.class));

		storageValidators = Map.of(
				StorageCategoryEnum.SFTP, systemConfigurationHelperServiceImpl::validateSftp,
				StorageCategoryEnum.CLOUD, systemConfigurationHelperServiceImpl::validateCloud);

		mailValidators = Map.of(
				MailProvidersEnum.SMTP, this::validateSmtp,
				MailProvidersEnum.MAILGUN, systemConfigurationHelperServiceImpl::validateMailgun);
	}

	@Override
	@Transactional
	public SystemConfiguration createOrUpdateSystemConfiguration(SystemConfiguration config, SaveAction action,
			String updEncryptionIndex) {
		String username = SecurityContextUtil.currentUserIdOrThrow();

		log.info(ReportsConstants.LOG_SYS_CONFIG_CREATE_OR_UPDATE, config.getProductName(), action);

		final int LAST_STEP = 4;

		if (SaveAction.FINAL_SUBMIT.equals(action) && config.getStepsCompleted() != null
				&& config.getStepsCompleted() < LAST_STEP) {

			log.warn(ReportsConstants.LOG_SYS_CONFIG_FINAL_SUBMIT_EARLY, config.getStepsCompleted(),
					config.getProductName());

			action = SaveAction.AUTO_SAVE;
		}

		Instant now = Instant.now();

		SystemConfiguration existing = systemConfigurationRepository.findByProductName(config.getProductName()).orElse(null);

		SystemConfiguration decryptedCopy = null;

		// BACKEND SAFETY: prevent early FINAL_SUBMIT
		if (SaveAction.FINAL_SUBMIT.equals(action)) {

			boolean isFirstSave = (existing == null);

			boolean isStepProgressing = existing != null && config.getStepsCompleted() != null
					&& existing.getStepsCompleted() != null
					&& config.getStepsCompleted() > existing.getStepsCompleted();

			if (isFirstSave || isStepProgressing) {

				log.warn(ReportsConstants.LOG_SYS_CONFIG_FINAL_SUBMIT_EARLY_CONVERT, config.getStepsCompleted(),
						config.getProductName());

				action = SaveAction.AUTO_SAVE;
			}
		}

		// =========================
		// UPDATE EXISTING RECORD
		// =========================
		if (existing != null && Boolean.FALSE.equals(existing.getIsDeleted())) {

			log.info(ReportsConstants.LOG_SYS_CONFIG_EXISTING_FOUND, existing.getProductName(), existing.getActive(),
					existing.getVersion());

			if (SaveAction.FINAL_SUBMIT.equals(action) && Boolean.TRUE.equals(existing.getActive())
					&& !existing.getId().equals(config.getId())) {

				throw new DuplicateConfigException(
						ReportsConstants.ERR_CONFIG_ALREADY_FINALIZED + config.getProductName());
			}

			// FIX: merge FIRST so reportFormat/reportType come from DB if missing
			systemConfigurationHelperServiceImpl.mergeMissingFields(existing, config);

			if (SaveAction.FINAL_SUBMIT.equals(action)) {

				log.info(ReportsConstants.LOG_SYS_CONFIG_FINAL_SUBMIT_DECRYPT_START, config.getProductName());

				if (updEncryptionIndex == null || updEncryptionIndex.isBlank()) {
					throw new ValidationException(ReportsConstants.ERR_UPD_ENCRYPTION_INDEX_REQUIRED);
				}

				try {

					decryptedCopy = ObjectCloner.deepCopy(config, SystemConfiguration.class);

					systemConfigurationHelperServiceImpl.decryptSensitiveFields(config, updEncryptionIndex);

				} catch (IllegalArgumentException ex) {

					throw new ValidationException(ReportsConstants.ERR_INVALID_ENCRYPTED_PAYLOAD + ex.getMessage());

				} catch (SecurityException ex) {

					throw new ValidationException(ReportsConstants.ERR_ENCRYPTION_KEY_MISMATCH);

				} catch (Exception ex) {

					log.error(ReportsConstants.LOG_SYS_CONFIG_FINAL_SUBMIT_DECRYPT_FAILED_UPDATE, ex);

					throw new ServiceOperationException(ReportsConstants.ERR_PROCESS_ENCRYPTED_CONFIG_FAILED, ex);
				}

				// validate AFTER merge
				systemConfigurationHelperServiceImpl.applyTemplateDefaults(config, action);
			}

			config.setId(existing.getId());
			config.setCreatedAt(existing.getCreatedAt());
			config.setCreatedBy(username);
			config.setIsDeleted(false);
			config.setVersion(existing.getVersion());
			config.setActive(SaveAction.FINAL_SUBMIT.equals(action));

			SystemConfiguration updated = systemConfigurationRepository.update(config);

			log.info(ReportsConstants.LOG_SYS_CONFIG_UPDATED, updated.getProductName(), updated.getActive(),
					updated.getVersion());

			// REDIS SYNC (update)
			try {
				redisService.update(ReportsConstants.COLLECTION_SYSTEM_CONFIG, updated, updated.getId());
			} catch (Exception e) {
				log.warn("Redis unavailable. Mongo updated successfully.");
			}

			return SaveAction.FINAL_SUBMIT.equals(action) ? decryptedCopy : updated;
		}

		// CREATE NEW RECORD
		log.info(ReportsConstants.LOG_SYS_CONFIG_CREATE_NEW, config.getProductName(), action);

		if (SaveAction.FINAL_SUBMIT.equals(action) || config.getReportFormat() != null) {

			systemConfigurationHelperServiceImpl.applyTemplateDefaults(config, action);
		}

		config.setCreatedAt(now);
		config.setCreatedBy(username);
		config.setIsDeleted(false);
		config.setVersion(ReportsConstants.DEFAULT_VERSION);
		config.setActive(SaveAction.FINAL_SUBMIT.equals(action));

		if (SaveAction.FINAL_SUBMIT.equals(action)) {

			if (updEncryptionIndex == null || updEncryptionIndex.isBlank()) {
				throw new MissingEncryptionIndexException(ReportsConstants.ERR_UPD_ENCRYPTION_INDEX_MANDATORY);
			}

			try {

				decryptedCopy = ObjectCloner.deepCopy(config, SystemConfiguration.class);

				systemConfigurationHelperServiceImpl.decryptSensitiveFields(config, updEncryptionIndex);

			} catch (Exception e) {

				log.error(ReportsConstants.LOG_SYS_CONFIG_FINAL_SUBMIT_DECRYPT_FAILED_CREATE, e);

				throw new InvalidEncryptedPayloadException(ReportsConstants.ERR_UNABLE_TO_DECRYPT_FIELDS);
			}
		}

		SystemConfiguration created = systemConfigurationRepository.save(config);

		log.info(ReportsConstants.LOG_SYS_CONFIG_CREATED, created.getProductName(), created.getActive(),
				created.getVersion());

		// REDIS SYNC (create)
		try {
			redisService.create(ReportsConstants.COLLECTION_SYSTEM_CONFIG, created, created.getId());
		} catch (Exception e) {
			log.warn("Redis unavailable. Mongo saved successfully.");
		}

		return SaveAction.FINAL_SUBMIT.equals(action) ? decryptedCopy : created;
	}

	@Override
	@Transactional
	public SystemConfiguration update(String id, SystemConfiguration updatedConfig, SaveAction action,
			String updEncryptionIndex) {
		String username = SecurityContextUtil.currentUserIdOrThrow();

		log.info(ReportsConstants.LOG_SYS_CONFIG_UPDATE_INVOKED, id, updatedConfig.getProductName(), action);

		SystemConfiguration existing = systemConfigurationRepository.findById(id).orElse(null);

		if (existing == null) {
			SystemConfiguration correctedArchived = createArchivedSystemConfigCorrectionIfExists(id, updatedConfig, username);
			if (correctedArchived != null) {
				return correctedArchived;
			}
			log.info(ReportsConstants.LOG_SYS_CONFIG_NOT_FOUND, id);
			throw new ResourceNotFoundException(ReportsConstants.SYSTEMCONFIGURATION_NOT_FOUND_WITH_ID + id);
		}

		log.info(ReportsConstants.LOG_SYS_CONFIG_EXISTING_LOADED, existing.getId(), existing.getVersion(),
				existing.getActive());

		SystemConfiguration decryptedCopy = null;

		if (SaveAction.FINAL_SUBMIT.equals(action)) {

			log.info(ReportsConstants.LOG_SYS_CONFIG_FINAL_SUBMIT_VALIDATE_INDEX, id);

			if (updEncryptionIndex == null || updEncryptionIndex.isBlank()) {
				log.info(ReportsConstants.LOG_SYS_CONFIG_MISSING_ENCRYPTION_INDEX, id);
				throw new MissingEncryptionIndexException(ReportsConstants.ERR_UPD_ENCRYPTION_INDEX_MANDATORY);
			}

			try {

				decryptedCopy = ObjectCloner.deepCopy(updatedConfig, SystemConfiguration.class);

				log.info(ReportsConstants.LOG_SYS_CONFIG_DECRYPT_START, id);

				systemConfigurationHelperServiceImpl.decryptSensitiveFields(updatedConfig, updEncryptionIndex);

				log.info(ReportsConstants.LOG_SYS_CONFIG_DECRYPT_SUCCESS, id);

			} catch (Exception e) {

				log.info(ReportsConstants.LOG_SYS_CONFIG_DECRYPT_FAILED, id, e);

				throw new InvalidEncryptedPayloadException(ReportsConstants.ERR_UNABLE_TO_DECRYPT_FIELDS);
			}
		}

		SystemConfiguration before = ObjectCloner.deepCopy(existing, SystemConfiguration.class);

		boolean semanticChange = systemConfigurationHelperServiceImpl.hasMeaningfulChanges(existing, updatedConfig);

		log.info(ReportsConstants.LOG_SYS_CONFIG_SEMANTIC_EVAL, id, semanticChange);

		if (semanticChange) {

			log.info(ReportsConstants.LOG_SYS_CONFIG_SEMANTIC_CHANGE, id);

			historyHelper.saveHistory(existing, ReportsConstants.MSG_AFTER_UPDATE);

			updatedConfig.setVersion(before.getVersion() + 1);
			updatedConfig.setUpdatedAt(Instant.now());
			updatedConfig.setUpdatedBy(username);

			log.info(ReportsConstants.LOG_SYS_CONFIG_VERSION_INCREMENTED, id, updatedConfig.getVersion());

		} else {

			updatedConfig.setVersion(before.getVersion());
			updatedConfig.setUpdatedAt(Instant.now());

			log.info(ReportsConstants.LOG_SYS_CONFIG_NO_SEMANTIC_CHANGE, id);
		}

		log.info(ReportsConstants.LOG_SYS_CONFIG_APPLY_DEFAULTS, id, action);

		if (updatedConfig.getReportFormat() == null || updatedConfig.getReportFormat().isEmpty()) {

			systemConfigurationHelperServiceImpl.applyTemplateDefaults(updatedConfig, action);
		}

		systemConfigurationHelperServiceImpl.applyTemplateDefaults(updatedConfig, action);

		updatedConfig.setId(existing.getId());
		updatedConfig.setIsDeleted(false);

		// UPDATE (source of truth)
		SystemConfiguration updated = systemConfigurationRepository.update(updatedConfig);

		log.info(ReportsConstants.LOG_SYS_CONFIG_UPDATED_SUMMARY, updated.getId(), updated.getVersion(),
				updated.getActive());

		log.info(ReportsConstants.LOG_SYS_CONFIG_UPDATED_DETAIL, updated);

		// REDIS SYNC (added only this block)
		try {
			redisService.update(ReportsConstants.COLLECTION_SYSTEM_CONFIG, updated, updated.getId());
		} catch (Exception e) {
			log.warn("Redis unavailable. Mongo updated successfully.");
		}

		return SaveAction.FINAL_SUBMIT.equals(action) ? decryptedCopy : updated;
	}

	private SystemConfiguration createArchivedSystemConfigCorrectionIfExists(String id,
			SystemConfiguration updatedConfig, String username) {
		ArchivalRetrieveResponse archived = archivalRetrievalService.retrieveById(ReportsConstants.COLLECTION_SYSTEM_CONFIG,
				id);
		if (archived == null || archived.getTier() == ArchivalTier.NOT_FOUND || archived.getTier() == ArchivalTier.HOT) {
			return null;
		}

		Map<String, Object> correctedFields = objectMapper.convertValue(updatedConfig, Map.class);
		correctedFields.entrySet().removeIf(e -> e.getValue() == null);
		correctedFields.remove(ReportsConstants.ID);
		correctedFields.remove("id");

		if (correctedFields.isEmpty()) {
			throw new IllegalArgumentException("No correction fields provided for archived record");
		}

		ArchivalCorrectionRequest correctionRequest = new ArchivalCorrectionRequest();
		correctionRequest.setCollectionName(ReportsConstants.COLLECTION_SYSTEM_CONFIG);
		correctionRequest.setId(id);
		correctionRequest.setCorrectedFields(correctedFields);
		correctionRequest.setReason("Archived system configuration correction via update API");

		archivalCorrectionService.createCorrection(correctionRequest, username);
		return archivalLookupService.findByIdWithFallback(ReportsConstants.COLLECTION_SYSTEM_CONFIG, id,
				SystemConfiguration.class);
	}

	@Override
	public Page<SystemConfiguration> getAll(Pageable pageable) {
		List<SystemConfiguration> allConfigs = systemConfigurationRepository.findAllNotDeleted();
		if (allConfigs.isEmpty()) {
			throw new DataNotFoundException(ReportsConstants.NO_SYSTEMCONFIGURATION_RECORDS_FOUND);
		}
		int start = (int) pageable.getOffset();
		int end = Math.min((start + pageable.getPageSize()), allConfigs.size());
		List<SystemConfiguration> pageContent = allConfigs.subList(start, end);
		return new PageImpl<>(pageContent, pageable, allConfigs.size());
	}

	@Override
	public Optional<SystemConfiguration> getById(String id, String updEncryptionIndex) {

		SystemConfiguration config = null;

		// Try Redis first
		try {
			config = redisService.getById(ReportsConstants.COLLECTION_SYSTEM_CONFIG, id, SystemConfiguration.class);
		} catch (Exception e) {
			log.warn("Redis unavailable. Falling back to Mongo.");
		}

		// If not found in Redis Ã¢â€ â€™ Fetch from Mongo
		if (config == null) {

			config = systemConfigurationRepository.findByIdNotDeleted(id).orElse(null);

			if (config == null) {
				config = archivalLookupService.findByIdWithFallback(
						ReportsConstants.COLLECTION_SYSTEM_CONFIG,
						id,
						SystemConfiguration.class);
			}

			if (config == null) {
				throw new ResourceNotFoundException(ReportsConstants.SYSTEMCONFIGURATION_NOT_FOUND_WITH_ID + id);
			}

			// Warm Redis cache
			try {
				redisService.create(ReportsConstants.COLLECTION_SYSTEM_CONFIG, config, config.getId());
			} catch (Exception e) {
				log.warn("Redis write failed after Mongo fetch.");
			}
		}

		try {
			// Encrypt response for UI
			systemConfigurationHelperServiceImpl.encryptSensitiveFields(config, updEncryptionIndex);

		} catch (IllegalArgumentException e) {

			log.warn(ReportsConstants.LOG_SYS_CONFIG_ENCRYPTION_INDEX_INVALID, id, e);

			throw new ResponseEncryptionException(ReportsConstants.ERR_INVALID_ENCRYPTION_INDEX_FOR_RESPONSE, e);

		} catch (Exception e) {

			log.error(ReportsConstants.LOG_SYS_CONFIG_ENCRYPT_RESPONSE_FAILED, id, e);

			throw new ResponseEncryptionException(ReportsConstants.ERR_RESPONSE_ENCRYPTION_FAILED, e);
		}

		return Optional.ofNullable(config);
	}

	@Override
	public SystemConfiguration getById(String id) {

		SystemConfiguration config = null;

		//  Try Redis first
		try {
			config = redisService.getById(ReportsConstants.COLLECTION_SYSTEM_CONFIG, id, SystemConfiguration.class);
		} catch (Exception e) {
			log.warn("Redis unavailable. Falling back to Mongo.");
		}

		//  If not in Redis Ã¢â€ â€™ fetch from Mongo
		if (config == null) {

			config = systemConfigurationRepository.findByIdNotDeleted(id).orElse(null);

			if (config == null) {
				config = archivalLookupService.findByIdWithFallback(
						ReportsConstants.COLLECTION_SYSTEM_CONFIG,
						id,
						SystemConfiguration.class);
			}

			//  Warm Redis cache (only if found)
			if (config != null) {
				try {
					redisService.create(ReportsConstants.COLLECTION_SYSTEM_CONFIG, config, config.getId());
				} catch (Exception e) {
					log.warn("Redis write failed after Mongo fetch.");
				}
			}
		}

		return config;
	}

	@Override
	public Optional<SystemConfiguration> getByModuleName(String moduleName) {
		return systemConfigurationRepository.findByProductNameNotDeleted(moduleName);
	}

	@Override
	@Transactional
	public SystemConfiguration deleteConfigById(String id) {
		String username = SecurityContextUtil.currentUserIdOrThrow();

		try {

			SystemConfiguration existing = systemConfigurationRepository.findById(id).orElse(null);

			if (existing == null) {
				throw new ResourceNotFoundException(ReportsConstants.SYSTEMCONFIGURATION_NOT_FOUND_WITH_ID + id);
			}

			if (Boolean.TRUE.equals(existing.getIsDeleted())) {
				throw new SystemConfigurationAlreadyDeletedException(
						ReportsConstants.ERR_SYSTEMCONFIG_ALREADY_DELETED + id);
			}

			existing.setActive(false);
			existing.setIsDeleted(true);
			existing.setDeletedAt(Instant.now());
			existing.setDeletedBy(username);
			existing.setDeleteReason(ReportsConstants.DELETE_REASON_USER_REQUEST);

			//  Update (source of truth)
			SystemConfiguration updated = systemConfigurationRepository.update(existing);

			// Remove from Redis cache
			try {
				redisService.delete(ReportsConstants.COLLECTION_SYSTEM_CONFIG, id, SystemConfiguration.class);
			} catch (Exception e) {
				log.warn("Redis unavailable. Mongo deleted successfully.");
			}

			return updated;

		} catch (Exception e) {

			throw new SystemConfigurationDeleteException(ReportsConstants.ERR_SYSTEMCONFIG_DELETE_FAILED, e);
		}
	}

	@Override
	public List<ProductInfoDTO> getAllFilteredProductNames() {
		log.info(ReportsConstants.LOG_SYS_CONFIG_FETCH_ALL_PRODUCT_NAMES);
		List<SystemConfiguration> allConfigs = systemConfigurationRepository.findAllNotDeleted();
		log.info(ReportsConstants.LOG_SYS_CONFIG_ALL_CONFIGS, allConfigs);
		if (allConfigs.isEmpty()) {
			log.info(ReportsConstants.LOG_SYS_CONFIG_NO_ACTIVE);
			return Collections.emptyList();
		}
		Set<String> configuredProducts = reportsConfigurationRepository.findAll()
				.stream().filter(rc -> Boolean.FALSE.equals(rc.getIsDeleted()))
				.map(ReportsConfiguration::getProductName).filter(StringUtils::hasText).collect(Collectors.toSet());
		log.info(ReportsConstants.LOG_SYS_CONFIG_CONFIGURED_PRODUCTS, configuredProducts);
		return allConfigs.stream().filter(cfg -> StringUtils.hasText(cfg.getProductName()))
				.filter(cfg -> configuredProducts.isEmpty() || !configuredProducts.contains(cfg.getProductName()))
				.map(cfg -> new ProductInfoDTO(cfg.getProductName(), cfg.getDescription())).distinct()
				.collect(Collectors.toList());
	}

	@Override
	public List<ProductInfoDTO> getAllProductNames() {
		List<SystemConfiguration> allConfigs = systemConfigurationRepository.findAllNotDeleted();
		if (allConfigs.isEmpty()) {
			return Collections.emptyList();
		}
		return allConfigs.stream().filter(cfg -> StringUtils.hasText(cfg.getProductName()))
				.map(cfg -> new ProductInfoDTO(cfg.getProductName(), cfg.getDescription())).distinct()
				.collect(Collectors.toList());
	}

	@Override
	public SystemConfiguration fetchByProductName(String productName) {
		if (!StringUtils.hasText(productName)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_PRODUCT_NAME_EMPTY);
		}
		SystemConfiguration config = systemConfigurationRepository.findByProductNameNotDeleted(productName.trim())
				.orElse(null);
		if (config == null) {
			throw new ResourceNotFoundException(ReportsConstants.ERR_SYSTEMCONFIG_NOT_FOUND_FOR_PRODUCT + productName);
		}
		return config;
	}

	@Override
	public List<String> fetchDeliveryChannels(String productName) {
		SystemConfiguration config = systemConfigurationRepository.findByProductName(productName).orElse(null);
		Set<String> deliveryChannels = new LinkedHashSet<>();
		if (config != null) {
//			if (config.getMailProvider() != null) {
//				deliveryChannels.add(config.getMailProvider().name());
//			}
		}
		return new ArrayList<>(deliveryChannels);
	}

	@Override
	public List<String> fetchStorageChannels(String productName) {
		SystemConfiguration config = systemConfigurationRepository.findByProductName(productName).orElse(null);
		Set<String> deliveryChannels = new LinkedHashSet<>();
		if (config != null) {
			if (config.getStorageProvider() != null && !config.getStorageProvider().isEmpty()) {
				config.getStorageProvider().forEach(sp -> deliveryChannels.add(sp.name()));
			}
		}
		return new ArrayList<>(deliveryChannels);
	}

	@Override
	public Object mapToProviderClass(String providerType, ObjectMapper mapper, Object requestObject) {
		Optional<ValidationFailure> providerTypeFailure = PROVIDER_TYPE_SPEC.validate(providerType);
		if (providerTypeFailure.isPresent()) {
			throw new IllegalArgumentException(providerTypeFailure.get().message());
		}
		String normalizedProvider = providerType.trim().toUpperCase();
		ProviderClassMapper providerClassMapper = providerClassMappers.get(normalizedProvider);
		if (providerClassMapper == null) {
			throw new UnsupportedProviderException(ReportsConstants.ERR_UNSUPPORTED_PROVIDER_TYPE + providerType);
		}
		try {
			return providerClassMapper.map(mapper, requestObject);
		} catch (IllegalArgumentException e) {
			// Jackson mapping failure
			throw new ProviderMappingException(ReportsConstants.ERR_PROVIDER_MAPPING_FAILED + providerType, e);
		}
	}

	@Override
	public CommonResponseObject validateStorage(FileStorageInfo storage) {
		Optional<ValidationFailure> storageFailure = STORAGE_VALIDATION_SPEC.validate(storage);
		if (storageFailure.isPresent()) {
			return CommonResponseObject.buildResponse(false, storageFailure.get().message(),
					Map.of(ReportsConstants.KEY_CONNECTION_ACTIVE, false), HttpStatus.BAD_REQUEST.value(),
					Instant.now());
		}
		StorageValidator storageValidator = storageValidators.get(storage.getProvider());
		if (storageValidator == null) {
			return CommonResponseObject.buildResponse(false,
					ReportsConstants.ERR_UNSUPPORTED_STORAGE_PROVIDER + storage.getProvider(),
					Map.of(ReportsConstants.KEY_CONNECTION_ACTIVE, false), HttpStatus.BAD_REQUEST.value(),
					Instant.now());
		}
		try {
			storageValidator.validate(storage);
			Map<String, Object> response = objectMapper.convertValue(storage, Map.class);
			response.put(ReportsConstants.KEY_CONNECTION_ACTIVE, true);
			return CommonResponseObject.buildResponse(true, ReportsConstants.MSG_STORAGE_VALIDATION_SUCCESS, response,
					HttpStatus.OK.value(), Instant.now());
		} catch (StorageValidationException e) {
			return CommonResponseObject.buildResponse(false, e.getMessage(),
					Map.of(ReportsConstants.KEY_CONNECTION_ACTIVE, false), HttpStatus.UNPROCESSABLE_ENTITY.value(),
					Instant.now());
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_STORAGE_VALIDATION_FAILED, e);
			return CommonResponseObject.buildResponse(false, ReportsConstants.MSG_STORAGE_VALIDATION_FAILED,
					Map.of(ReportsConstants.KEY_CONNECTION_ACTIVE, false), HttpStatus.INTERNAL_SERVER_ERROR.value(),
					Instant.now());
		}
	}

	// ROLLBACK
	@Override
	@Transactional
	public SystemConfiguration rollbackSystemConfig(String productName, Integer version) {
		if (!StringUtils.hasText(productName) || version == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_PRODUCT_AND_VERSION_REQUIRED);
		}
		SystemConfigHistory history = historyHelper.findHistory(productName, version);
		if (history == null) {
			throw new ResourceNotFoundException(
					ReportsConstants.ERR_HISTORY_NOT_FOUND + productName + ReportsConstants.SEPARATOR_COMMA
							+ ReportsConstants.KEY_VERSION + ReportsConstants.SEPARATOR_EQUALS + version);
		}
		try {
			// Restore snapshot
			SystemConfiguration oldConfig = objectMapper.readValue(history.getSnapshotJson(),
					SystemConfiguration.class);
			SystemConfiguration current = fetchByProductName(productName);
			if (current == null) {
				throw new ResourceNotFoundException(ReportsConstants.ERR_ACTIVE_SYSTEM_CONFIG_NOT_FOUND + productName);
			}
			// Preserve identity, bump version
			oldConfig.setId(current.getId());
			oldConfig.setVersion(
					current.getVersion() == null ? ReportsConstants.DEFAULT_VERSION : current.getVersion() + 1);
			oldConfig.setUpdatedAt(Instant.now());
			SystemConfiguration restored = systemConfigurationRepository.update(oldConfig);
			historyHelper.saveHistory(restored, ReportsConstants.MSG_ROLLBACK_TO_VERSION + version);
			return restored;
		} catch (JsonProcessingException e) {
			throw new SystemConfigurationRollbackException(ReportsConstants.ERR_ROLLBACK_DESERIALIZE_FAILED, e);
		} catch (Exception e) {
			throw new SystemConfigurationRollbackException(ReportsConstants.ERR_ROLLBACK_FAILED, e);
		}
	}

	@Override
	public CommonResponseObject validateMail(MailConfig mailConfig) {
		Optional<ValidationFailure> mailFailure = MAIL_VALIDATION_SPEC.validate(mailConfig);
		if (mailFailure.isPresent()) {
			throw new MailValidationException(mailFailure.get().message());
		}
		MailValidator mailValidator = mailValidators.get(mailConfig.getProvider());
		if (mailValidator == null) {
			throw new UnsupportedProviderException(
					ReportsConstants.ERR_UNSUPPORTED_MAIL_PROVIDER + mailConfig.getProvider());
		}
		return mailValidator.validate(mailConfig);
	}

	@FunctionalInterface
	private interface ProviderClassMapper {
		Object map(ObjectMapper mapper, Object requestObject);
	}

	@FunctionalInterface
	private interface StorageValidator {
		void validate(FileStorageInfo storageInfo);
	}

	@FunctionalInterface
	private interface MailValidator {
		CommonResponseObject validate(MailConfig mailConfig);
	}

	@Override
	public CommonResponseObject validateSmtp(MailConfig mailConfig) {
		Optional<ValidationFailure> smtpFailure = SMTP_VALIDATION_SPEC.validate(mailConfig);
		if (smtpFailure.isPresent()) {
			throw new MailValidationException(smtpFailure.get().message());
		}
		Properties props = new Properties();
		props.put(ReportsConstants.MAIL_SMTP_HOST, mailConfig.getHost());
		props.put(ReportsConstants.MAIL_SMTP_PORT, String.valueOf(mailConfig.getPort()));
		props.put(ReportsConstants.MAIL_SMTP_AUTH, String.valueOf(mailConfig.isAuth()));
		props.put(ReportsConstants.MAIL_SMTP_STARTTLS, String.valueOf(mailConfig.isStartTls()));
		props.put(ReportsConstants.MAIL_SMTP_SSL, String.valueOf(mailConfig.isSsl()));
		props.put(ReportsConstants.MAIL_SMTP_CONNECTION_TIMEOUT, ReportsConstants.SMTP_TIMEOUT_MS);
		props.put(ReportsConstants.MAIL_SMTP_TIMEOUT, ReportsConstants.SMTP_TIMEOUT_MS);
		props.put(ReportsConstants.MAIL_SMTP_WRITE_TIMEOUT, ReportsConstants.SMTP_TIMEOUT_MS);
		try {
			Session session = Session.getInstance(props, new jakarta.mail.Authenticator() {
				@Override
				protected PasswordAuthentication getPasswordAuthentication() {
					return new PasswordAuthentication(mailConfig.getUsername(), mailConfig.getPassword());
				}
			});
			Message message = new MimeMessage(session);
			message.setFrom(new InternetAddress(mailConfig.getFromEmail()));
			message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(mailConfig.getUsername()));
			message.setSubject(ReportsConstants.MSG_SMTP_TEST_SUBJECT);
			message.setText(ReportsConstants.MSG_SMTP_TEST_BODY);
			Transport.send(message);
			Map<String, Object> responseMap = new ObjectMapper().convertValue(mailConfig, Map.class);
			responseMap.put(ReportsConstants.KEY_CONNECTION_ACTIVE, true);
			return CommonResponseObject.buildResponse(true, ReportsConstants.MSG_MAIL_VALIDATION_SUCCESS, responseMap,
					HttpStatus.OK.value(), Instant.now());
		} catch (AuthenticationFailedException e) {
			throw new MailValidationException(ReportsConstants.ERR_SMTP_AUTH_FAILED);
		} catch (MessagingException e) {
			throw new MailValidationException(ReportsConstants.ERR_SMTP_CONNECTION_FAILED);
		}
	}

    @Override
    @Transactional
    public CustomFieldExcelUploadResponse saveFromExcel(
        FileUploadMetadata fileMeta,
        String productName,
        Integer version,
        DatabaseConfig datbaseConfig,
        Object collections) throws IOException {

        CustomFieldExcelUploadResponse response =
            new CustomFieldExcelUploadResponse();

        String username = SecurityContextUtil.currentUserIdOrThrow();

        try {

            log.info(
                "Reload started | product={} | fileMeta={} | collections={}",
                productName,
                fileMeta,
                collections
            );

            // Validate metadata
            if (fileMeta == null ||
                fileMeta.getFileName() == null ||
                fileMeta.getFileName().isBlank()) {

                throw new ServiceOperationException(
                    "Custom field excel metadata missing for product : "
                        + productName
                );
            }

            // Load Excel
            MultipartFile excelFile =
                fileStorageService.loadFileAsMultipartFile(
                    fileMeta.getFileName()
                );

            if (excelFile == null || excelFile.isEmpty()) {
                throw new ServiceOperationException(
                    "Excel file not found : "
                        + fileMeta.getFileName()
                );
            }

            log.info(
                "Excel loaded | file={} | size={}",
                excelFile.getOriginalFilename(),
                excelFile.getSize()
            );

            // Parse Excel
            ExcelParseResult parseResult =
                systemConfigurationHelperServiceImpl.parseExcel(
                    excelFile,
                    productName,
                    version,
                    datbaseConfig,
                    collections
                );

            if (parseResult == null) {
                throw new ServiceOperationException(
                    "Excel parsing returned null for product : "
                        + productName
                );
            }

            response.setSuccessConfigs(
                parseResult.getSuccessConfigs()
            );

            response.setFailures(
                parseResult.getFailures()
            );

            log.info(
                "Parse result | success={} | failures={}",
                parseResult.getSuccessConfigs().size(),
                parseResult.getFailures().size()
            );

            // No valid configs Ã¢â€ â€™ return instead of exception
            if (parseResult.getSuccessConfigs() == null ||
                parseResult.getSuccessConfigs().isEmpty()) {

                log.warn(
                    "No valid configs after reload for product={}",
                    productName
                );

                response.setPartialSuccess(false);
                response.setSavedConfig(null);

                return response;
            }

            // Existing config
            CustomFieldConfig existing =
                customFieldConfigRepository
                    .findByProductNameActiveLatest(productName)
                    .orElse(null);

            // First save
            if (existing == null) {

                CustomFieldConfig entity =
                    new CustomFieldConfig();

                entity.setProductName(productName);
                entity.setCustomFieldConfigData(
                    parseResult.getSuccessConfigs()
                );

                entity.setVersion(1);
                entity.setIsLatest(true);
                entity.setActive(true);
                entity.setIsDeleted(false);

                entity.setCreatedAt(Instant.now());
                entity.setUpdatedAt(Instant.now());

                CustomFieldConfig saved =
                    customFieldConfigRepository
                        .save(entity);

                response.setSavedConfig(saved);

                response.setPartialSuccess(
                    !parseResult.getFailures().isEmpty()
                );

                return response;
            }

            // No changes
            if (!customFieldConfigHelperServiceImpl
                .hasMeaningfulChanges(
                    existing.getCustomFieldConfigData(),
                    parseResult.getSuccessConfigs())) {

                log.info(
                    "No changes detected for product={}",
                    productName
                );

                response.setSavedConfig(existing);

                response.setPartialSuccess(
                    !parseResult.getFailures().isEmpty()
                );

                return response;
            }

            // History archive
            try {

                CustomFieldConfigHistory history =
                    new CustomFieldConfigHistory();

                history.setParentConfigId(
                    existing.getId()
                );

                history.setProductName(
                    existing.getProductName()
                );

                history.setVersion(
                    existing.getVersion()
                );

                history.setSnapshotJson(
                    objectMapper.writeValueAsString(
                        existing
                    )
                );

                history.setCreatedAt(
                    existing.getCreatedAt()
                );

                history.setArchivedAt(
                    Instant.now()
                );

                customFieldConfigHistoryRepository
                    .save(history);

            } catch (Exception e) {

                log.error(
                    "History archive failed product={}",
                    productName,
                    e
                );
            }

            // Update existing
            existing.setCustomFieldConfigData(
                parseResult.getSuccessConfigs()
            );

            existing.setVersion(
                existing.getVersion() + 1
            );

            existing.setUpdatedAt(
                Instant.now()
            );

            existing.setUpdatedBy(
                username
            );

            CustomFieldConfig updated =
                customFieldConfigRepository
                    .update(existing);

            response.setSavedConfig(updated);

            response.setPartialSuccess(
                !parseResult.getFailures().isEmpty()
            );

            return response;

        } catch (DataAccessException ex) {

            log.error(
                "Mongo update failed product={}",
                productName,
                ex
            );

            throw ex;

        } catch (Exception ex) {

            log.error(
                "Reload failed | product={} | file={} | collections={}",
                productName,
                fileMeta != null
                    ? fileMeta.getFileName()
                    : null,
                collections,
                ex
            );

            throw new ServiceOperationException(
                ReportsConstants
                    .ERR_CUSTOM_FIELD_CONFIG_UPDATE_FAILED
                    + productName,
                ex
            );
        }
    }
}
