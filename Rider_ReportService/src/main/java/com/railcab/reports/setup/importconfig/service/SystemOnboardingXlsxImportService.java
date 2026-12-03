package com.railcab.reports.setup.importconfig.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.FieldDataType;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportScope;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.FieldMeta;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.setup.importconfig.dto.BulkImportResult;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SystemOnboardingXlsxImportService {

	private static final String SHEET_SYSTEM_CONFIG = "SystemConfig";
	private static final String SHEET_DATABASE_CONFIG = "DatabaseConfig";
	private static final String SHEET_STORAGE_CONFIG = "StorageConfig";
	private static final String SHEET_REPORT_CAPABILITIES = "ReportCapabilities";
	private static final String SHEET_CUSTOM_FIELD_INDEX = "CustomFieldIndex";

	private final XlsxWorkbookReader reader;
	private final SystemConfigurationService systemConfigurationService;
	private final CustomFieldConfigService customFieldConfigService;

	public BulkImportResult importWorkbook(MultipartFile file, SaveAction action, String updEncryptionIndex) throws Exception {
		BulkImportResult result = new BulkImportResult();
		try (Workbook workbook = reader.open(file)) {
			SystemConfiguration config = buildSystemConfiguration(workbook);
			result.setProductName(config.getProductName());
			SystemConfiguration savedSystemConfig = systemConfigurationService.createOrUpdateSystemConfiguration(
					config,
					action == null ? SaveAction.AUTO_SAVE : action,
					updEncryptionIndex);
			result.setSystemConfiguration(savedSystemConfig);

			CustomFieldConfig savedCustomFields = saveCustomFields(workbook, config.getProductName(), result);
			result.setCustomFieldConfiguration(savedCustomFields);
			result.setSuccess(result.getErrors().isEmpty());
			return result;
		}
	}

	private SystemConfiguration buildSystemConfiguration(Workbook workbook) {
		Map<String, String> systemRow = reader.firstRow(workbook, SHEET_SYSTEM_CONFIG)
				.orElseThrow(() -> new IllegalArgumentException("SystemConfig sheet must contain one row"));
		String productName = reader.value(systemRow, "productName");
		if (productName == null || productName.isBlank()) {
			throw new IllegalArgumentException("SystemConfig.productName is required");
		}
		String businessTimeZone = reader.value(systemRow, "businessTimeZone");
		reader.validateZone(businessTimeZone);

		SystemConfiguration config = new SystemConfiguration();
		config.setProductName(productName);
		config.setTenantId(reader.value(systemRow, "tenantId"));
		config.setDescription(reader.value(systemRow, "description"));
		config.setBusinessTimeZone(businessTimeZone);
		config.setReportScope(reader.enumValue(systemRow, "reportScope", ReportScope.class));
		config.setMerchantConfigEndpoint(reader.value(systemRow, "merchantConfigEndpoint"));
		config.setAuthToken(reader.value(systemRow, "authToken"));
		config.setActive(reader.bool(systemRow, "active", true));
		config.setStepsCompleted(reader.integer(systemRow, "stepsCompleted"));
		config.setAesKey(reader.value(systemRow, "aesKey"));

		applyDatabaseConfig(workbook, config);
		applyStorageConfig(workbook, config);
		applyReportCapabilities(workbook, config);
		return config;
	}

	private void applyDatabaseConfig(Workbook workbook, SystemConfiguration config) {
		reader.firstRow(workbook, SHEET_DATABASE_CONFIG).ifPresent(row -> {
			DatabaseConfig databaseConfig = new DatabaseConfig();
			databaseConfig.setProductName(config.getProductName());
			databaseConfig.setDatabaseProvider(reader.enumValue(row, "databaseProvider", DatabaseProvidersEnum.class));
			databaseConfig.setDatabaseUri(reader.value(row, "databaseUri"));
			databaseConfig.setDremioDatabaseUri(reader.value(row, "dremioDatabaseUri"));
			databaseConfig.setUsername(reader.value(row, "username"));
			databaseConfig.setPassword(reader.value(row, "password"));
			databaseConfig.setSource(reader.value(row, "source"));
			databaseConfig.setCatalogName(reader.value(row, "catalogName"));
			databaseConfig.setKeyStorePassword(reader.value(row, "keyStorePassword"));
			databaseConfig.setUseEncryption(reader.bool(row, "useEncryption", false));
			config.setDatabaseConfig(databaseConfig);
			config.setDatabaseProvider(databaseConfig.getDatabaseProvider());
		});
	}

	private void applyStorageConfig(Workbook workbook, SystemConfiguration config) {
		List<FileStorageInfo> storageInfos = new ArrayList<>();
		for (Map<String, String> row : reader.readSheet(workbook, SHEET_STORAGE_CONFIG)) {
			FileStorageInfo storageInfo = new FileStorageInfo();
			storageInfo.setProvider(reader.enumValue(row, "provider", StorageCategoryEnum.class));
			storageInfo.setCloudVendorProvider(reader.enumValue(row, "cloudVendorProvider",
					com.railcab.reports.constants.EnumHelper.CloudVendorEnum.class));
			storageInfo.setRegion(reader.value(row, "region"));
			storageInfo.setAccessKeyId(reader.value(row, "accessKeyId"));
			storageInfo.setSecretKey(reader.value(row, "secretKey"));
			storageInfo.setBucketName(reader.value(row, "bucketName"));
			storageInfo.setBucketPath(reader.value(row, "bucketPath"));
			storageInfo.setAzureAccountName(reader.value(row, "azureAccountName"));
			storageInfo.setAzureAccountKey(reader.value(row, "azureAccountKey"));
			storageInfo.setAzureContainer(reader.value(row, "azureContainer"));
			storageInfo.setGcpProjectId(reader.value(row, "gcpProjectId"));
			storageInfo.setGcpServiceAccountJson(reader.value(row, "gcpServiceAccountJson"));
			storageInfo.setGcsBucket(reader.value(row, "gcsBucket"));
			storageInfo.setMountPath(reader.value(row, "mountPath"));
			storageInfo.setSftpHost(reader.value(row, "sftpHost"));
			Integer sftpPort = reader.integer(row, "sftpPort");
			storageInfo.setSftpPort(sftpPort == null ? 0 : sftpPort);
			storageInfo.setSftpUser(reader.value(row, "sftpUser"));
			storageInfo.setSftpPassword(reader.value(row, "sftpPassword"));
			storageInfo.setRemoteDir(reader.value(row, "remoteDir"));
			if (storageInfo.getProvider() != null) {
				storageInfos.add(storageInfo);
			}
		}
		if (!storageInfos.isEmpty()) {
			config.setFileStorageInfo(storageInfos);
			config.setStorageProvider(storageInfos.stream().map(FileStorageInfo::getProvider).distinct().toList());
		}
	}

	private void applyReportCapabilities(Workbook workbook, SystemConfiguration config) {
		reader.firstRow(workbook, SHEET_REPORT_CAPABILITIES).ifPresent(row -> {
			config.setReportFormat(reader.enumList(row, "reportFormat", ReportFormatEnum.class));
			config.setReportType(reader.enumList(row, "reportType", ReportTypeEnum.class));
			config.setMaxAllowedHeaderCountForPdf(reader.integer(row, "maxAllowedHeaderCountForPdf"));
			config.setMaxAllowedRowCountForPdf(reader.longValue(row, "maxAllowedRowCountForPdf"));
			config.setMaxAllowedHeaderCountForXLSX(reader.integer(row, "maxAllowedHeaderCountForXLSX"));
			config.setMaxAllowedRowCountForXLSX(reader.longValue(row, "maxAllowedRowCountForXLSX"));
			config.setXlsxRowsPerFileLimit(reader.longValue(row, "xlsxRowsPerFileLimit"));
			config.setXlsxRowsPerSheetLimit(reader.longValue(row, "xlsxRowsPerSheetLimit"));
			config.setXlsxOverflowMode(reader.enumList(row, "xlsxOverflowMode", XlsxOverflowMode.class));
		});
	}

	private CustomFieldConfig saveCustomFields(Workbook workbook, String productName, BulkImportResult result) {
		List<CustomFieldConfigData> mappings = new ArrayList<>();
		for (Map<String, String> indexRow : reader.readSheet(workbook, SHEET_CUSTOM_FIELD_INDEX)) {
			String collection = reader.value(indexRow, "sourceCollection");
			String sheetName = reader.value(indexRow, "sheetName");
			if (collection == null || collection.isBlank() || sheetName == null || sheetName.isBlank()) {
				result.addError(SHEET_CUSTOM_FIELD_INDEX, reader.integer(indexRow, "_rowNumber"), productName,
						"sourceCollection and sheetName are required");
				continue;
			}
			CustomFieldConfigData configData = parseCustomFieldSheet(workbook, sheetName, collection, result);
			if (configData != null) {
				configData.setActive(reader.bool(indexRow, "active", true));
				mappings.add(configData);
			}
		}
		if (mappings.isEmpty()) {
			return null;
		}
		CustomFieldConfig request = new CustomFieldConfig();
		request.setProductName(productName);
		request.setCustomFieldConfigData(mappings);
		request.setActive(true);
		request.setIsDeleted(false);
		request.setIsLatest(true);

		CustomFieldConfig existing = customFieldConfigService.getConfigIfExistsByProductName(productName);
		CustomFieldConfig saved;
		if (existing == null) {
			saved = customFieldConfigService.saveCustomConfigs(request);
		} else {
			request.setId(existing.getId());
			saved = customFieldConfigService.updateCustomConfig(request);
		}
		result.setCustomFieldCollectionCount(mappings.size());
		return saved;
	}

	private CustomFieldConfigData parseCustomFieldSheet(Workbook workbook, String sheetName, String collection,
			BulkImportResult result) {
		List<FieldMeta> fields = new ArrayList<>();
		for (Map<String, String> row : reader.readSheet(workbook, sheetName)) {
			String fieldName = reader.value(row, "fieldName");
			if (fieldName == null || fieldName.isBlank()) {
				continue;
			}
			try {
				FieldMeta meta = new FieldMeta();
				meta.setFieldName(fieldName);
				meta.setHeaderName(required(row, "headerName", sheetName, fieldName));
				meta.setDataType(reader.enumValue(required(row, "dataType", sheetName, fieldName), FieldDataType.class));
				meta.setSensitive(reader.bool(row, "sensitive", false));
				meta.setAmountGroup(reader.bool(row, "amountGroup", false));
				meta.setDateGroup(reader.bool(row, "dateGroup", false));
				fields.add(meta);
			} catch (Exception ex) {
				result.addError(sheetName, reader.integer(row, "_rowNumber"), fieldName, ex.getMessage());
			}
		}
		if (fields.isEmpty()) {
			result.addError(sheetName, null, collection, "No valid custom fields found");
			return null;
		}
		CustomFieldConfigData configData = new CustomFieldConfigData();
		configData.setSourceCollection(collection);
		configData.setFields(fields);
		configData.setActive(true);
		return configData;
	}

	private String required(Map<String, String> row, String key, String sheetName, String reference) {
		String value = reader.value(row, key);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(sheetName + "." + key + " is required for " + reference);
		}
		return value;
	}
}
