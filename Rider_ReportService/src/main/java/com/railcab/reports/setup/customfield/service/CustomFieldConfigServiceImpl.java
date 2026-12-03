package com.railcab.reports.setup.customfield.service;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.FieldMeta;
import com.railcab.reports.exceptions.DuplicateConfigException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.model.CustomFieldConfigHistory;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigServiceHelperImpl;
import com.railcab.reports.util.security.SecurityContextUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomFieldConfigServiceImpl implements CustomFieldConfigService {

	private final CustomFieldConfigRepository customFieldConfigRepository;

	private final CustomFieldConfigHistoryRepository customFieldConfigHistoryRepository;

	private final CustomFieldConfigServiceHelperImpl customFieldConfigHelperServiceImpl;

	private final ObjectMapper objectMapper;

	private ReportRedisService redisService;

	private final ArchivalLookupService archivalLookupService;
	private final ArchivalRetrievalService archivalRetrievalService;
	private final ArchivalCorrectionService archivalCorrectionService;

	@Override
	public List<CustomFieldConfig> getAllConfigs() {
		List<CustomFieldConfig> configs = customFieldConfigRepository.findAllActiveLatest();
		if (configs == null || configs.isEmpty()) {
			throw new ResourceNotFoundException(ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND);
		}
		return configs;
	}

	@Override
	@Transactional
	public CustomFieldConfig saveCustomConfigs(CustomFieldConfig request) {
		String username = SecurityContextUtil.currentUserIdOrThrow();
		// Business validation
		CustomFieldConfig existing = customFieldConfigRepository.findByProductName(request.getProductName()).orElse(null);
		if (existing != null && existing.getIsDeleted().equals(false)) {
			throw new DuplicateConfigException(
					ReportsConstants.CUSTOMFIELDCONFIG_ALREADY_EXISTS_FOR_PRODUCT + request.getProductName());
		}
		try {
			CustomFieldConfig entity = new CustomFieldConfig(null, request.getProductName(),
					request.getCustomFieldConfigData());
			entity.setVersion(1);
			entity.setIsLatest(true);
			entity.setIsDeleted(false);
			entity.setActive(true);
			entity.setCreatedAt(Instant.now());
			entity.setCreatedBy(username);
			// Save (source of truth)
			CustomFieldConfig saved = customFieldConfigRepository.save(entity);
			// Sync Redis
			try {
				redisService.create(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG, saved, saved.getId());
			} catch (Exception e) {
				log.warn("Redis unavailable. Mongo saved successfully.");
			}
			return saved;
		} catch (DataAccessException ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_SAVE_DB_ERROR, ex);
			throw ex;
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_SAVE_UNEXPECTED, ex);
			throw new ServiceOperationException(ReportsConstants.FAILED_TO_SAVE_CUSTOMFIELDCONFIGS, ex);
		}
	}

	@Override
	public CustomFieldConfig getConfigById(String id) {

		CustomFieldConfig config = null;
		// Try Redis first
		try {
			config = redisService.getById(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG, id, CustomFieldConfig.class);
		} catch (Exception e) {
			log.warn("Redis unavailable. Falling back to Mongo.");
		}
		// If not found in Redis -> fetch from Mongo
		if (config == null) {
			config = customFieldConfigRepository.findByIdActiveLatest(id).orElse(null);

			if (config == null) {
				config = archivalLookupService.findByIdWithFallback(
						ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG,
						id,
						CustomFieldConfig.class);
			}

			if (config == null) {
				throw new ResourceNotFoundException(ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_BY_ID + id);
			}
			// Warm Redis cache
			try {
				redisService.create(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG, config, config.getId());
			} catch (Exception e) {
				log.warn("Redis write failed after Mongo fetch.");
			}
		}

		return config;
	}

	@Override
	@Transactional
	public CustomFieldConfig updateCustomConfig(CustomFieldConfig request) {
		String username = SecurityContextUtil.currentUserIdOrThrow();
		try {
			CustomFieldConfig existing = customFieldConfigRepository.findByProductName(request.getProductName()).orElse(null);
			if (existing == null) {
				CustomFieldConfig correctedArchived = createArchivedCustomFieldCorrectionIfExists(request, username);
				if (correctedArchived != null) {
					return correctedArchived;
				}
				throw new ResourceNotFoundException(ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_FOR_PRODUCT);
			}
			// CHANGE DETECTION
			if (customFieldConfigHelperServiceImpl.hasMeaningfulChanges(existing.getCustomFieldConfigData(),
					request.getCustomFieldConfigData())) {
				log.info(ReportsConstants.LOG_CUSTOM_FIELD_NO_CHANGES, request.getProductName());
				return existing;
			}
			log.info(ReportsConstants.LOG_CUSTOM_FIELD_UPDATING, existing.getId(), existing.getVersion());
			// 1: Archive old version
			CustomFieldConfigHistory history = new CustomFieldConfigHistory();
			history.setParentConfigId(existing.getId());
			history.setProductName(existing.getProductName());
			history.setSnapshotJson(objectMapper.writeValueAsString(existing));
			history.setVersion(existing.getVersion());
			history.setCreatedAt(Instant.now());
			existing.setUpdatedAt(Instant.now());
			existing.setUpdatedBy(username);
			history.setArchivedAt(Instant.now());
			customFieldConfigHistoryRepository.save(history);
			// 2: Update latest config (KEEP SAME ID)
			existing.setCustomFieldConfigData(request.getCustomFieldConfigData());
			existing.setVersion(existing.getVersion() + 1);
			// Update (source of truth)
			CustomFieldConfig updated = customFieldConfigRepository.update(existing);
			// Sync Redis
			try {
				redisService.update(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG, updated, updated.getId());
			} catch (Exception e) {
				log.warn("Redis unavailable. Mongo updated successfully.");
			}
			return updated;
		} catch (DataAccessException ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_UPDATE_DB_ERROR, ex);
			throw ex;
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_UPDATE_UNEXPECTED, ex);
			throw new ServiceOperationException(
					ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_UPDATE_FAILED + request.getProductName(), ex);
		}
	}

	private CustomFieldConfig createArchivedCustomFieldCorrectionIfExists(CustomFieldConfig request, String username) {
		if (request.getId() == null || request.getId().isBlank()) {
			return null;
		}

		ArchivalRetrieveResponse archived = archivalRetrievalService.retrieveById(
				ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG,
				request.getId());
		if (archived == null || archived.getTier() == ArchivalTier.NOT_FOUND || archived.getTier() == ArchivalTier.HOT) {
			return null;
		}

		Map<String, Object> correctedFields = objectMapper.convertValue(request, Map.class);
		correctedFields.entrySet().removeIf(e -> e.getValue() == null);
		correctedFields.remove(ReportsConstants.ID);
		correctedFields.remove("id");

		if (correctedFields.isEmpty()) {
			throw new IllegalArgumentException("No correction fields provided for archived custom field config");
		}

		ArchivalCorrectionRequest correctionRequest = new ArchivalCorrectionRequest();
		correctionRequest.setCollectionName(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG);
		correctionRequest.setId(request.getId());
		correctionRequest.setCorrectedFields(correctedFields);
		correctionRequest.setReason("Archived custom field configuration correction via update API");

		archivalCorrectionService.createCorrection(correctionRequest, username);
		return archivalLookupService.findByIdWithFallback(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG, request.getId(),
				CustomFieldConfig.class);
	}

	@Override
	@Transactional
	public CustomFieldConfig deleteConfigById(String id) {
		String username = SecurityContextUtil.currentUserIdOrThrow();

		CustomFieldConfig existing = customFieldConfigRepository.findById(id).orElse(null);

		if (existing == null || Boolean.TRUE.equals(existing.getIsDeleted())) {

			throw new ResourceNotFoundException(ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_OR_DELETED + id);
		}

		try {

			existing.setActive(false);
			existing.setIsDeleted(true);
			existing.setIsLatest(false);
			existing.setDeletedAt(Instant.now());
			existing.setDeletedBy(username);
			// existing.setDeletedBy("SYSTEM");
			// Update (source of truth)
			CustomFieldConfig updated = customFieldConfigRepository.update(existing);
            // Remove from Redis cache
			try {
				redisService.delete(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG, id, CustomFieldConfig.class);
			} catch (Exception e) {
				log.warn("Redis unavailable. Mongo deleted successfully.");
			}
			return updated;
		} catch (DataAccessException ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_DELETE_DB_ERROR, id, ex);
			throw ex;
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_DELETE_UNEXPECTED, id, ex);
			throw new ServiceOperationException(ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_DELETE_FAILED, ex);
		}
	}

	@Override
	public CustomFieldConfig getConfigByProductName(String productName) {
		try {
			CustomFieldConfig config = customFieldConfigRepository.findByProductNameActiveLatest(productName).orElse(null);
			if (config == null) {
				throw new ResourceNotFoundException(
						ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_FOR_PRODUCT + productName);
			}
			return config;
		} catch (DataAccessException ex) {
			// Mongo / DB failure
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_DB_ERROR, productName, ex);
			throw ex;
		} catch (Exception ex) {
			// Unexpected system failure
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_UNEXPECTED, productName, ex);
			throw new ServiceOperationException(
					ReportsConstants.FAILED_TO_FETCH_CUSTOMFIELDCONFIG_FOR_PRODUCT + productName, ex);
		}
	}
	@Override
	public CustomFieldConfig getConfigIfExistsByProductName(String productName) {
		try {
			return customFieldConfigRepository.findByProductNameActiveLatest(productName.trim()).orElse(null);
		} catch (DataAccessException ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_DB_ERROR, productName, ex);
			throw ex;
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_UNEXPECTED, productName, ex);
			throw new ServiceOperationException(
					ReportsConstants.FAILED_TO_FETCH_CUSTOMFIELDCONFIG_FOR_PRODUCT + productName, ex);
		}
	}

	@Override
	public Map<String, Object> getFieldsByProductAndCollection(String productName, String collectionName) {
		try {
			CustomFieldConfig mapping = customFieldConfigRepository.findByProductNameActiveLatest(productName).orElse(null);
			if (mapping == null) {
				throw new ResourceNotFoundException(
						ReportsConstants.ERR_CUSTOM_FIELD_CONFIG_NOT_FOUND_FOR_PRODUCT + productName);
			}
			CustomFieldConfigData collectionConfig = mapping.getCustomFieldConfigData().stream()
					.filter(data -> collectionName.equalsIgnoreCase(data.getSourceCollection())).findFirst()
					.orElseThrow(() -> new ResourceNotFoundException(
							ReportsConstants.ERR_CUSTOM_FIELDS_NOT_FOUND_FOR_PRODUCT_AND_COLLECTION + productName
									+ ReportsConstants.ERR_CUSTOM_FIELDS_NOT_FOUND_FOR_COLLECTIONS + collectionName));
			// Convert List<FieldMeta> to Map<String, String>
			Map<String, String> fieldsMap = collectionConfig.getFields().stream().filter(Objects::nonNull)
					.collect(Collectors.toMap(FieldMeta::getFieldName, FieldMeta::getHeaderName,
							(oldVal, newVal) -> oldVal, // handle duplicates safely
							LinkedHashMap::new // preserve order
					));
			Map<String, Object> responseMap = new HashMap<>();
			responseMap.put(ReportsConstants.COLLECTIONNAME, collectionConfig.getSourceCollection());
			responseMap.put(ReportsConstants.FIELDS, fieldsMap);
			responseMap.put(ReportsConstants.UNFILTEREDFIELDS, collectionConfig.getFields());
			return responseMap;
		} catch (DataAccessException ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FIELDS_DB_ERROR, productName, collectionName, ex);
			throw ex;
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FIELDS_UNEXPECTED, productName, collectionName, ex);
			throw new ServiceOperationException(ReportsConstants.FAILED_TO_FETCH_CUSTOMFIELDCONFIG_FOR_PRODUCT
					+ productName + ReportsConstants.AND_COLLECTION + collectionName, ex);
		}
	}

}
