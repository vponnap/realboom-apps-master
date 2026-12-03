package com.railcab.reports.setup.customfield.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.HelperUtil;
import com.railcab.reports.util.web.RequestMapperUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * REST controller that manages CRUD operations and lookup APIs for Custom Field
 * Configurations used in the Reports module.
 * <p>
 * Custom field configurations allow dynamic mapping of MongoDB collections,
 * fields, and product-specific metadata required for building customizable
 * reports. This controller exposes APIs to create, update, fetch, delete, and
 * query custom field mapping structures on a per-product basis.
 * </p>
 *
 * <p>
 * <b>Available Endpoints:</b>
 * </p>
 * <ul>
 * <li>Create new custom field configurations</li>
 * <li>Fetch by ID</li>
 * <li>Fetch all configurations</li>
 * <li>Update existing configuration</li>
 * <li>Delete configuration by ID</li>
 * <li>Fetch source collections for a product</li>
 * <li>Fetch fields by product name and collection name</li>
 * </ul>
 */
@RestController
@RequestMapping(ReportsConstants.API_CUSTOMFIELD)
@RequiredArgsConstructor
@Slf4j
public class CustomFieldConfigController {

	private final CustomFieldConfigService customFieldConfigService;
	private final HelperUtil helper;
	private final ArchivalSearchService archivalSearchService;

	@PostMapping(ReportsConstants.PATH_CREATE)
	public ResponseEntity<CommonResponseObject> saveCustomFieldMappings(@RequestBody CommonRequestObject reqObj) {
		helper.validateRequest(reqObj, ReportsConstants.CUSTOM_FIELD_CONFIG_REQUEST_INVALID);
		CustomFieldConfig request = RequestMapperUtil.map(reqObj, CustomFieldConfig.class);
		CustomFieldConfig saved = customFieldConfigService.saveCustomConfigs(request);
		return ApiResponseHelper.ok(ReportsConstants.CUSTOM_FIELD_CONFIG_SAVED_SUCCESSFULLY, saved);
	}

	@PostMapping(ReportsConstants.PATH_INQ)
	public ResponseEntity<CommonResponseObject> getCustomMappings(@RequestBody CommonRequestObject reqObj) {
		helper.validateRequest(reqObj, ReportsConstants.REQUEST_BODY_NULL);
		CustomFieldConfig request = RequestMapperUtil.map(reqObj, CustomFieldConfig.class);
		if (request.getId() == null || request.getId().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.CUSTOM_FIELD_CONFIG_ID_REQUIRED);
		}
		CustomFieldConfig config = customFieldConfigService.getConfigById(request.getId());
		// service throws ResourceNotFoundException if not found
		return ApiResponseHelper.ok(ReportsConstants.CUSTOMFIELDCONFIG_FETCH_SUCCESS, config);
	}

	@PostMapping("/search")
	public ResponseEntity<CommonResponseObject> search(@RequestBody CommonRequestObject requestObj) {
		ArchivalSearchRequest payload = RequestMapperUtil.map(requestObj, ArchivalSearchRequest.class);
		payload.setCollectionName(ReportsConstants.COLLECTION_CUSTOM_FIELD_CONFIG);
		ArchivalSearchResponse response = archivalSearchService.search(payload);
		return ApiResponseHelper.ok("Custom field search completed", response);
	}

	@GetMapping(ReportsConstants.PATH_GET_ALL)
	public ResponseEntity<CommonResponseObject> getAllCustomMappings() {
		List<CustomFieldConfig> allMappings = customFieldConfigService.getAllConfigs();
		// service throws ResourceNotFoundException if empty
		return ApiResponseHelper.ok(ReportsConstants.ALL_CUSTOMFIELDCONFIGS_FETCHED_SUCCESSFULLY, allMappings);
	}

	@PostMapping(ReportsConstants.PATH_UPDATE)
	public ResponseEntity<CommonResponseObject> updateCustomFieldMappings(@RequestBody CommonRequestObject reqObj) {
		helper.validateRequest(reqObj, ReportsConstants.CUSTOM_FIELD_CONFIG_UPDATE_REQUEST_INVALID);
		CustomFieldConfig request = RequestMapperUtil.map(reqObj, CustomFieldConfig.class);
		CustomFieldConfig updated = customFieldConfigService.updateCustomConfig(request);
		// service throws ResourceNotFoundException / DuplicateConfigException
		return ApiResponseHelper.ok(ReportsConstants.CUSTOMFIELDCONFIG_UPDATED_SUCCESSFULLY, updated);
	}

	@PostMapping(ReportsConstants.PATH_DELETE)
	public ResponseEntity<CommonResponseObject> deleteCustomConfig(@RequestBody CommonRequestObject reqObj) {
		helper.validateRequest(reqObj, ReportsConstants.REQUEST_BODY_NULL);
		CustomFieldConfig request = RequestMapperUtil.map(reqObj, CustomFieldConfig.class);
		if (request.getId() == null || request.getId().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.CUSTOM_FIELD_CONFIG_ID_REQUIRED);
		}
		CustomFieldConfig deleted = customFieldConfigService.deleteConfigById(request.getId());
		// service throws ResourceNotFoundException if not found
		return ApiResponseHelper.ok(ReportsConstants.CUSTOMFIELDCONFIG_DELETED_SUCCESSFULLY, deleted);
	}

	@PostMapping(ReportsConstants.PATH_CUSTOMFIELDS_SOURCE_COLLECTIONS)
	public ResponseEntity<CommonResponseObject> getSourceCollectionsByProductName(
			@RequestBody CommonRequestObject reqObj) {
		helper.validateRequest(reqObj, ReportsConstants.REQUEST_BODY_NULL);
		CustomFieldConfig request = RequestMapperUtil.map(reqObj, CustomFieldConfig.class);
		String productName = request.getProductName();
		if (productName == null || productName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.PRODUCT_NAME_IS_REQUIRED);
		}
		CustomFieldConfig config = customFieldConfigService.getConfigByProductName(productName);
		// service throws ResourceNotFoundException if not found
		List<String> sourceCollections = config.getCustomFieldConfigData().stream()
				.map(CustomFieldConfigData::getSourceCollection).filter(s -> s != null && !s.isBlank()).distinct()
				.toList();
		Map<String, Object> responseMap = Map.of(ReportsConstants.COLLECTIONS, sourceCollections);
		return ApiResponseHelper.ok(ReportsConstants.SOURCE_COLLECTIONS_FETCH_SUCCESS, responseMap);
	}

	@PostMapping(ReportsConstants.PATH_CUSTOMFIELDS_FIELDS)
	public ResponseEntity<CommonResponseObject> getFieldsByProductAndCollection(
			@RequestBody CommonRequestObject reqObj) {
		helper.validateRequest(reqObj, ReportsConstants.REQUEST_BODY_NULL);
		Map<String, Object> requestMap = RequestMapperUtil.map(reqObj, Map.class);
		String productName = (String) requestMap.get(ReportsConstants.PRODUCT_NAME);
		String collectionName = (String) requestMap.get(ReportsConstants.COLLECTIONAME);
		if (productName == null || productName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.PRODUCT_NAME_IS_REQUIRED);
		}
		if (collectionName == null || collectionName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.COLLECTION_NAME_IS_REQUIRED);
		}
		Map<String, Object> response = customFieldConfigService.getFieldsByProductAndCollection(productName,
				collectionName);
		return ApiResponseHelper.ok(ReportsConstants.FIELDS_FETCH_SUCCESS, response);
	}

}
