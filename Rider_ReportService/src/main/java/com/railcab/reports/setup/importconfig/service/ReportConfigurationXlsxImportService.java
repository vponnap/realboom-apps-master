package com.railcab.reports.setup.importconfig.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.railcab.reports.constants.EnumHelper.CronScheduleType;
import com.railcab.reports.constants.EnumHelper.DayOfWeekEnum;
import com.railcab.reports.constants.EnumHelper.ExpectedDateFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.setup.importconfig.dto.BulkImportResult;
import com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReportConfigurationXlsxImportService {

	private static final String SHEET_REPORT_CONFIG = "ReportConfig";
	private static final String SHEET_REPORT_COLUMNS = "ReportColumns";
	private static final String SHEET_REPORT_PROCESSING = "ReportProcessing";
	private static final String SHEET_REPORT_FILTERS = "ReportFilters";
	private static final String SHEET_REPORT_SCHEDULES = "ReportSchedules";
	private static final String SHEET_REPORT_DELIVERY = "ReportDelivery";
	private static final String SHEET_REPORT_ACCESS = "ReportAccess";

	private final XlsxWorkbookReader reader;
	private final SystemConfigurationService systemConfigurationService;
	private final ReportsConfigurationService reportsConfigurationService;

	public BulkImportResult importWorkbook(MultipartFile file, boolean autoSave) throws Exception {
		BulkImportResult result = new BulkImportResult();
		try (Workbook workbook = reader.open(file)) {
			List<Map<String, String>> reportRows = reader.readSheet(workbook, SHEET_REPORT_CONFIG);
			if (reportRows.isEmpty()) {
				throw new IllegalArgumentException("ReportConfig sheet must contain at least one row");
			}
			String productName = required(reportRows.get(0), "productName", SHEET_REPORT_CONFIG, "row 2");
			result.setProductName(productName);
			SystemConfiguration systemConfiguration = systemConfigurationService.fetchByProductName(productName);

			Map<String, ReportSpec> specsByCode = new LinkedHashMap<>();
			for (Map<String, String> row : reportRows) {
				String rowProductName = required(row, "productName", SHEET_REPORT_CONFIG, "row " + reader.value(row, "_rowNumber"));
				if (!Objects.equals(productName, rowProductName)) {
					result.addError(SHEET_REPORT_CONFIG, reader.integer(row, "_rowNumber"), rowProductName,
							"Bulk report import supports one productName per workbook");
					continue;
				}
				ReportSpec spec = buildBaseSpec(row, systemConfiguration);
				specsByCode.put(spec.getReportCode(), spec);
			}

			applyColumns(workbook, specsByCode, result);
			applyProcessing(workbook, specsByCode, result);
			applyFilters(workbook, specsByCode, result);
			applySchedules(workbook, specsByCode, result);
			applyDelivery(workbook, specsByCode, result);
			applyAccess(workbook, specsByCode, result);

			List<ReportSpec> specs = new ArrayList<>(specsByCode.values());
			specs.forEach(ReportSpec::ensureCron);
			ReportsConfiguration request = new ReportsConfiguration();
			request.setProductName(productName);
			request.setReportSpecifications(specs);
			request.setActive(!autoSave);
			request.setIsDeleted(false);

			ReportsConfiguration existing = reportsConfigurationService.getConfigByProductName(productName);
			ReportsConfiguration saved = existing == null
					? reportsConfigurationService.createOrUpdateReportConfiguration(request, autoSave)
					: updateExisting(existing, request);
			result.setReportsConfiguration(saved);
			result.setReportCount(specs.size());
			result.setSuccess(result.getErrors().isEmpty());
			return result;
		}
	}

	private ReportsConfiguration updateExisting(ReportsConfiguration existing, ReportsConfiguration request) {
		request.setId(existing.getId());
		Map<String, ReportSpec> mergedByCode = new LinkedHashMap<>();
		if (existing.getReportSpecifications() != null) {
			for (ReportSpec existingSpec : existing.getReportSpecifications()) {
				if (existingSpec != null && existingSpec.getReportCode() != null
						&& !Boolean.TRUE.equals(existingSpec.getDeleted())) {
					mergedByCode.put(existingSpec.getReportCode(), existingSpec);
				}
			}
		}
		request.getReportSpecifications().forEach(spec -> mergedByCode.put(spec.getReportCode(), spec));
		request.setReportSpecifications(new ArrayList<>(mergedByCode.values()));
		return reportsConfigurationService.updateReportConfiguration(existing.getId(), request);
	}

	private ReportSpec buildBaseSpec(Map<String, String> row, SystemConfiguration systemConfiguration) {
		String reportCode = required(row, "reportCode", SHEET_REPORT_CONFIG, "row " + reader.value(row, "_rowNumber"));
		ReportSpec spec = new ReportSpec();
		spec.setReportCode(reportCode);
		spec.setSourceCollection(required(row, "sourceCollection", SHEET_REPORT_CONFIG, reportCode));
		spec.setReportFormat(reader.enumValue(required(row, "reportFormat", SHEET_REPORT_CONFIG, reportCode),
				ReportFormatEnum.class));
		spec.setReportType(reader.enumValue(row, "reportType", ReportTypeEnum.class));
		spec.setOutputFileName(required(row, "outputFileName", SHEET_REPORT_CONFIG, reportCode));
		spec.setFileStorageChannel(reader.enumValue(row, "fileStorageChannel", StorageCategoryEnum.class));
		spec.setBusinessTimeZone(defaultString(reader.value(row, "businessTimeZone"), systemConfiguration.getBusinessTimeZone()));
		spec.setScheduleTimeZone(defaultString(reader.value(row, "scheduleTimeZone"), systemConfiguration.getBusinessTimeZone()));
		reader.validateZone(spec.getBusinessTimeZone());
		reader.validateZone(spec.getScheduleTimeZone());
		spec.setActive(reader.bool(row, "active", true));
		spec.setVisibleToAll(reader.bool(row, "visibleToAll", true));
		spec.setReportScope(systemConfiguration.getReportScope());
		spec.setTenantId(systemConfiguration.getTenantId());
		spec.setXlsxRowsPerFileLimit(reader.longValue(row, "xlsxRowsPerFileLimit"));
		spec.setXlsxRowsPerSheetLimit(reader.longValue(row, "xlsxRowsPerSheetLimit"));
		spec.setXlsxOverflowMode(reader.enumValue(row, "xlsxOverflowMode", XlsxOverflowMode.class));
		spec.setVersion(1);
		return spec;
	}

	private void applyColumns(Workbook workbook, Map<String, ReportSpec> specsByCode, BulkImportResult result) {
		Map<String, List<Map<String, String>>> rowsByCode = groupByReportCode(workbook, SHEET_REPORT_COLUMNS, result);
		for (Map.Entry<String, List<Map<String, String>>> entry : rowsByCode.entrySet()) {
			ReportSpec spec = specsByCode.get(entry.getKey());
			if (spec == null) {
				continue;
			}
			List<Map<String, String>> rows = entry.getValue().stream()
					.sorted(Comparator.comparing(row -> {
						Integer sortOrder = reader.integer(row, "sortOrder");
						return sortOrder == null ? Integer.MAX_VALUE : sortOrder;
					}))
					.toList();
			List<String> headerColumns = new ArrayList<>();
			Map<String, String> customizedHeaders = new LinkedHashMap<>();
			List<String> sensitiveColumns = new ArrayList<>();
			for (Map<String, String> row : rows) {
				String fieldName = reader.value(row, "fieldName");
				if (fieldName == null || fieldName.isBlank()) {
					continue;
				}
				headerColumns.add(fieldName);
				String headerName = reader.value(row, "headerName");
				if (headerName != null && !headerName.isBlank()) {
					customizedHeaders.put(fieldName, headerName);
				}
				if (reader.bool(row, "sensitive", false)) {
					sensitiveColumns.add(fieldName);
				}
			}
			spec.setHeaderColumns(headerColumns);
			spec.setCustomizedHeaderColumns(customizedHeaders);
			spec.setSensitiveColumns(sensitiveColumns);
		}
	}

	private void applyProcessing(Workbook workbook, Map<String, ReportSpec> specsByCode, BulkImportResult result) {
		for (Map<String, String> row : reader.readSheet(workbook, SHEET_REPORT_PROCESSING)) {
			ReportSpec spec = specFor(row, specsByCode, SHEET_REPORT_PROCESSING, result);
			if (spec == null) {
				continue;
			}
			spec.setDateFieldName(reader.value(row, "dateFieldName"));
			spec.setDateFieldType(reader.value(row, "dateFieldType"));
			spec.setDateFormat(reader.value(row, "dateFormat"));
			spec.setExpectedDateFormat(reader.enumValue(row, "expectedDateFormat", ExpectedDateFormatEnum.class));
			spec.setAmountFieldName(reader.value(row, "amountFieldName"));
			spec.setMdrAmountFieldName(reader.value(row, "mdrAmountFieldName"));
			spec.setNetAmountFieldName(reader.value(row, "netAmountFieldName"));
			spec.setGstAmountFieldName(reader.value(row, "gstAmountFieldName"));
			spec.setNetPayableAmountFieldName(reader.value(row, "netPayableAmountFieldName"));
			spec.setSortColumn(reader.value(row, "sortColumn"));
			spec.setFetchEntireCollection(reader.bool(row, "fetchEntireCollection", false));
		}
	}

	private void applyFilters(Workbook workbook, Map<String, ReportSpec> specsByCode, BulkImportResult result) {
		Map<String, List<Map<String, String>>> rowsByCode = groupByReportCode(workbook, SHEET_REPORT_FILTERS, result);
		for (Map.Entry<String, List<Map<String, String>>> entry : rowsByCode.entrySet()) {
			ReportSpec spec = specsByCode.get(entry.getKey());
			if (spec == null) {
				continue;
			}
			List<SearchFilterRequest> filters = entry.getValue().stream().map(row -> {
				SearchFilterRequest filter = new SearchFilterRequest();
				filter.setFieldName(reader.value(row, "fieldName"));
				filter.setFieldValue(reader.value(row, "value"));
				filter.setFieldType(reader.value(row, "dataType"));
				filter.setCondition(reader.value(row, "condition"));
				filter.setOperator(reader.value(row, "operator"));
				filter.setDateGroup(reader.bool(row, "dateGroup", false));
				return filter;
			}).filter(filter -> filter.getFieldName() != null && !filter.getFieldName().isBlank()).toList();
			spec.setFilters(filters);
			spec.setFiltersRequired(entry.getValue().stream().anyMatch(row -> reader.bool(row, "mandatory", false)));
		}
	}

	private void applySchedules(Workbook workbook, Map<String, ReportSpec> specsByCode, BulkImportResult result) {
		Map<String, List<Map<String, String>>> rowsByCode = groupByReportCode(workbook, SHEET_REPORT_SCHEDULES, result);
		for (Map.Entry<String, List<Map<String, String>>> entry : rowsByCode.entrySet()) {
			ReportSpec spec = specsByCode.get(entry.getKey());
			if (spec == null) {
				continue;
			}
			List<ReportScheduleConfig> schedules = entry.getValue().stream().map(row -> {
				ReportScheduleConfig schedule = new ReportScheduleConfig();
				schedule.setCronScheduleType(reader.enumValue(row, "cronScheduleType", CronScheduleType.class));
				schedule.setReportFrequency(reader.enumValue(row, "reportFrequency", ReportFrequencyEnum.class));
				schedule.setDayofWeek(reader.enumValue(row, "dayOfWeek", DayOfWeekEnum.class));
				schedule.setDayOfMonth(reader.value(row, "dayOfMonth"));
				schedule.setTime(reader.value(row, "time"));
				schedule.setCronExpression(reader.value(row, "cronExpression"));
				schedule.setScheduleTimeZone(defaultString(reader.value(row, "scheduleTimeZone"), spec.getScheduleTimeZone()));
				schedule.setScheduledFromDate(reader.localDate(row, "scheduledFromDate"));
				schedule.setScheduledToDate(reader.localDate(row, "scheduledToDate"));
				schedule.setActive(reader.bool(row, "active", true));
				schedule.ensureCron();
				return schedule;
			}).toList();
			spec.setSchedules(schedules);
			if (!schedules.isEmpty()) {
				schedules.get(0).applyTo(spec);
			}
		}
	}

	private void applyDelivery(Workbook workbook, Map<String, ReportSpec> specsByCode, BulkImportResult result) {
		for (Map<String, String> row : reader.readSheet(workbook, SHEET_REPORT_DELIVERY)) {
			ReportSpec spec = specFor(row, specsByCode, SHEET_REPORT_DELIVERY, result);
			if (spec == null) {
				continue;
			}
			StorageCategoryEnum storageChannel = reader.enumValue(row, "fileStorageChannel", StorageCategoryEnum.class);
			if (storageChannel != null) {
				spec.setFileStorageChannel(storageChannel);
			}
			spec.setEmailSubject(reader.value(row, "emailSubject"));
			spec.setEmailRecipients(reader.split(reader.value(row, "emailRecipients")));
			spec.setEmailCcRecipients(reader.split(reader.value(row, "emailCcRecipients")));
		}
	}

	private void applyAccess(Workbook workbook, Map<String, ReportSpec> specsByCode, BulkImportResult result) {
		for (Map<String, String> row : reader.readSheet(workbook, SHEET_REPORT_ACCESS)) {
			ReportSpec spec = specFor(row, specsByCode, SHEET_REPORT_ACCESS, result);
			if (spec == null) {
				continue;
			}
			spec.setVisibleToAll(reader.bool(row, "visibleToAll", spec.getVisibleToAll() == null || spec.getVisibleToAll()));
			spec.setAllowedDepartments(reader.split(reader.value(row, "allowedDepartments")));
			spec.setAllowedUserGroups(reader.split(reader.value(row, "allowedUserGroups")));
			spec.setAllowedUsers(reader.split(reader.value(row, "allowedUsers")));
			spec.setAllowedRoles(reader.split(reader.value(row, "allowedRoles")));
		}
	}

	private Map<String, List<Map<String, String>>> groupByReportCode(Workbook workbook, String sheetName,
			BulkImportResult result) {
		return reader.readSheet(workbook, sheetName).stream()
				.filter(row -> {
					String reportCode = reader.value(row, "reportCode");
					if (reportCode == null || reportCode.isBlank()) {
						result.addError(sheetName, reader.integer(row, "_rowNumber"), null, "reportCode is required");
						return false;
					}
					return true;
				})
				.collect(Collectors.groupingBy(row -> reader.value(row, "reportCode"), LinkedHashMap::new, Collectors.toList()));
	}

	private ReportSpec specFor(Map<String, String> row, Map<String, ReportSpec> specsByCode, String sheetName,
			BulkImportResult result) {
		String reportCode = reader.value(row, "reportCode");
		ReportSpec spec = specsByCode.get(reportCode);
		if (spec == null) {
			result.addError(sheetName, reader.integer(row, "_rowNumber"), reportCode, "ReportCode not found in ReportConfig");
		}
		return spec;
	}

	private String required(Map<String, String> row, String key, String sheetName, String reference) {
		String value = reader.value(row, key);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(sheetName + "." + key + " is required for " + reference);
		}
		return value;
	}

	private String defaultString(String value, String defaultValue) {
		return value == null || value.isBlank() ? defaultValue : value;
	}
}
