package com.railcab.reports.setup.reportsconfig.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.repository.ReportSpecHistoryRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ReportConfigurationServiceHelperImpl {

	private final ObjectMapper objectMapper;

	private final ReportSpecHistoryRepository reportSpecHistoryRepository;

	private final ReportsConfigurationRepository reportsConfigurationRepository;

	public ReportSpec normalizeNewReportSpec(String productName, ReportSpec spec) {
		if (spec.getReportCode() == null || spec.getReportCode().isBlank()) {
			spec.setReportCode(generate(productName, spec.getOutputFileName()));
		}
		spec.setVersion(1);
		spec.setLastExecutedAt(null);
		spec.setTotalRuns(0);
		spec.setSuccessCount(0);
		spec.setSuccessRate(0.0);
		if (spec.getActive() == null)
			spec.setActive(true);
		if (spec.getDeprecated() == null)
			spec.setDeprecated(false);
		spec.setCreatedAt(Instant.now());
		return spec;
	}

	public String generate(String productName, String reportName) {
		String base = (productName + ReportsConstants.UNDERSCORE + reportName).toUpperCase()
				.replaceAll(ReportsConstants.REGEX_NON_ALPHANUMERIC, ReportsConstants.UNDERSCORE)
				.replaceAll(ReportsConstants.REGEX_MULTIPLE_UNDERSCORES, ReportsConstants.UNDERSCORE);
		return base + "_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
	}

	public void applyUpdatableFields(ReportSpec src, ReportSpec target) {
		
		if (src.getSourceCollection() != null)
			target.setSourceCollection(src.getSourceCollection());
		if (src.getHeaderColumns() != null)
			target.setHeaderColumns(src.getHeaderColumns());
		if (src.getCustomizedHeaderColumns() != null)
			target.setCustomizedHeaderColumns(src.getCustomizedHeaderColumns());
		if (src.getSensitiveColumns() != null)
			target.setSensitiveColumns(src.getSensitiveColumns());
		if (src.getSourceCollections() != null)
			target.setSourceCollections(src.getSourceCollections());
		if (src.getMultiCollectionHeaderColumns() != null)
			target.setMultiCollectionHeaderColumns(src.getMultiCollectionHeaderColumns());
		if (src.getMultiCollectionCustomizedHeaderColumns() != null)
			target.setMultiCollectionCustomizedHeaderColumns(src.getMultiCollectionCustomizedHeaderColumns());
		if (src.getMultiCollectionSensitiveColumns() != null)
			target.setMultiCollectionSensitiveColumns(src.getMultiCollectionSensitiveColumns());
		if (src.getMultiCollectionAmountFieldName() != null)
			target.setMultiCollectionAmountFieldName(src.getMultiCollectionAmountFieldName());
		if (src.getMultiCollectionDateFieldName() != null)
			target.setMultiCollectionDateFieldName(src.getMultiCollectionDateFieldName());
		if (src.getAggregationTypeConfig() != null)
			target.setAggregationTypeConfig(src.getAggregationTypeConfig());
		if (src.getAmountFieldName() != null)
			target.setAmountFieldName(src.getAmountFieldName());
		if (src.getMdrAmountFieldName() != null)
			target.setMdrAmountFieldName(src.getMdrAmountFieldName());
		if (src.getNetAmountFieldName() != null)
			target.setNetAmountFieldName(src.getNetAmountFieldName());
		if (src.getGstAmountFieldName() != null)
			target.setGstAmountFieldName(src.getGstAmountFieldName());
		if (src.getNetPayableAmountFieldName() != null)
			target.setNetPayableAmountFieldName(src.getNetPayableAmountFieldName());
		if (src.getDateFormat() != null)
			target.setDateFormat(src.getDateFormat());
		if (src.getExpectedDateFormat() != null)
			target.setExpectedDateFormat(src.getExpectedDateFormat());
		if (src.getHeaderColor() != null)
			target.setHeaderColor(src.getHeaderColor());
//		if (src.getTransactionRules() != null)
//			target.setTransactionRules(src.getTransactionRules());
		if (src.getReportType() != null)
			target.setReportType(src.getReportType());
		if (src.getTemplateCode() != null)
			target.setTemplateCode(src.getTemplateCode());
		if (src.getTemplateVersion() != null)
			target.setTemplateVersion(src.getTemplateVersion());
		if (src.getHtmlTemplateCode() != null)
			target.setHtmlTemplateCode(src.getHtmlTemplateCode().isBlank() ? null : src.getHtmlTemplateCode());
//		if (src.getDeliveryChannel() != null)
//			target.setDeliveryChannel(src.getDeliveryChannel());
		if (src.getEmailRecipients() != null)
			target.setEmailRecipients(src.getEmailRecipients());
		if (src.getEmailCcRecipients() != null)
			target.setEmailCcRecipients(src.getEmailCcRecipients());
		if (src.getEmailSubject() != null)
			target.setEmailSubject(src.getEmailSubject());
		if (src.getCronScheduleType() != null)
			target.setCronScheduleType(src.getCronScheduleType());
		if (src.getReportFrequency() != null)
			target.setReportFrequency(src.getReportFrequency());
		if (src.getManualFrequency() != null)
			target.setManualFrequency(src.getManualFrequency());
		if (src.getCustomFrequency() != null)
			target.setCustomFrequency(src.getCustomFrequency());
		if (src.getSchedulerFrequency() != null)
			target.setSchedulerFrequency(src.getSchedulerFrequency());
		if (src.getManualFromDate() != null)
			target.setManualFromDate(src.getManualFromDate());
		if (src.getManualToDate() != null)
			target.setManualToDate(src.getManualToDate());
		if (src.getCustomFromDate() != null)
			target.setCustomFromDate(src.getCustomFromDate());
		if (src.getCustomToDate() != null)
			target.setCustomToDate(src.getCustomToDate());
		if (src.getDayofWeek() != null)
			target.setDayofWeek(src.getDayofWeek());
		if (src.getDayOfMonth() != null)
			target.setDayOfMonth(src.getDayOfMonth());
		if (src.getTime() != null)
			target.setTime(src.getTime());
		if (src.getCronExpression() != null)
			target.setCronExpression(src.getCronExpression()); // only if you allow manual cron
		if (src.getSchedules() != null)
			target.setSchedules(src.getSchedules());
		if (src.getSupportedExecutionModes() != null)
			target.setSupportedExecutionModes(src.getSupportedExecutionModes());
		if (src.getVisibleToAll() != null)
			target.setVisibleToAll(src.getVisibleToAll());
		if (src.getAllowedDepartments() != null)
			target.setAllowedDepartments(src.getAllowedDepartments());
		if (src.getAllowedUserGroups() != null)
			target.setAllowedUserGroups(src.getAllowedUserGroups());
		if (src.getAllowedUsers() != null)
			target.setAllowedUsers(src.getAllowedUsers());
		if (src.getAllowedRoles() != null)
			target.setAllowedRoles(src.getAllowedRoles());
		if (src.getReportScope() != null)
			target.setReportScope(src.getReportScope());
		if (src.getOwnerType() != null)
			target.setOwnerType(src.getOwnerType());
		if (src.getOwnerId() != null)
			target.setOwnerId(src.getOwnerId());
		if (src.getTenantId() != null)
			target.setTenantId(src.getTenantId());
		if (src.getDataSourceType() != null)
			target.setDataSourceType(src.getDataSourceType());
		if (src.getDataSourceRef() != null)
			target.setDataSourceRef(src.getDataSourceRef());
		if (src.getReusable() != null)
			target.setReusable(src.getReusable());
		if (src.getVisibleToMerchants() != null)
			target.setVisibleToMerchants(src.getVisibleToMerchants());
		if (src.getAssignableToMerchants() != null)
			target.setAssignableToMerchants(src.getAssignableToMerchants());
		if (src.getAllowMerchantOverride() != null)
			target.setAllowMerchantOverride(src.getAllowMerchantOverride());
		if (src.getConditionalExecution() != null)
			target.setConditionalExecution(src.getConditionalExecution());
		if (src.getMinRecordThreshold() != null)
			target.setMinRecordThreshold(src.getMinRecordThreshold());
		if (src.getSkipIfNoData() != null)
			target.setSkipIfNoData(src.getSkipIfNoData());
		if (src.getScheduleTimeZone() != null)
			target.setScheduleTimeZone(src.getScheduleTimeZone());
		if (src.getBusinessTimeZone() != null)
			target.setBusinessTimeZone(src.getBusinessTimeZone());
		if (src.getActive() != null)
			target.setActive(src.getActive());
		if (src.getDeprecated() != null)
			target.setDeprecated(src.getDeprecated());
		// Output filename: allow change but should remain unique (already validated in
		// update loop)
		if (src.getOutputFileName() != null && !src.getOutputFileName().isBlank()) {
			target.setOutputFileName(src.getOutputFileName());
		}
		if (src.getDateFieldName() != null)
			target.setDateFieldName(src.getDateFieldName());
		if (src.getDateFieldType() != null)
			target.setDateFieldType(src.getDateFieldType());
		// Channel / classification filters
		if (src.getDeviceChannels() != null)
			target.setDeviceChannels(src.getDeviceChannels());
		if (src.getAcquiringTypes() != null)
			target.setAcquiringTypes(src.getAcquiringTypes());
		if (src.getSettlementTypes() != null)
			target.setSettlementTypes(src.getSettlementTypes());
		if (src.getTransactionTypes() != null)
			target.setTransactionTypes(src.getTransactionTypes());
		if (src.getPaymentNetworks() != null)
			target.setPaymentNetworks(src.getPaymentNetworks());
		if (src.getSummaryTransactionTypes() != null)
			target.setSummaryTransactionTypes(src.getSummaryTransactionTypes());
		if (src.getBaseDateFieldType() != null)
			target.setBaseDateFieldType(src.getBaseDateFieldType());
		if (src.getBaseDateFieldName() != null)
			target.setBaseDateFieldName(src.getBaseDateFieldName());
		if (src.getBaseCollection() != null)
			target.setBaseCollection(src.getBaseCollection());
		if (src.getStepsCompleted() != null)
			target.setStepsCompleted(src.getStepsCompleted());
		if (src.getCustomizedColumns() != null)
			target.setCustomizedColumns(src.getCustomizedColumns());
		if (src.getSortColumn() != null)
			target.setSortColumn(src.getSortColumn());
		if (src.getFetchEntireCollection() != null)
			target.setFetchEntireCollection(src.getFetchEntireCollection());
		// Multi-collection flags
		target.setMultiCollection(src.isMultiCollection());
		target.setFiltersRequired(src.isFiltersRequired());
		target.setView(src.isView());
		target.setProductSpecific(src.isProductSpecific());
		target.setMerchantSpecific(src.isMerchantSpecific());
		if (src.getFilters() != null)
			target.setFilters(src.getFilters());
		if (src.getFileStorageChannel() != null)
			target.setFileStorageChannel(src.getFileStorageChannel());
		if(src.getRelationalJoin() != null)
			target.setRelationalJoin(src.getRelationalJoin());
		if(src.getJoins() != null)
			target.setJoins(src.getJoins());
		if (src.getViewName() != null)
			target.setViewName(src.getViewName());
		if (src.getMerchantSelectionType() != null)
			target.setMerchantSelectionType(src.getMerchantSelectionType());
		if (src.getMerchantIds() != null)
			target.setMerchantIds(src.getMerchantIds());
		if (src.getEtlEnabled() != null)
			target.setEtlEnabled(src.getEtlEnabled());
		if (src.getTriggerReportOnEtlCompletion() != null)
			target.setTriggerReportOnEtlCompletion(src.getTriggerReportOnEtlCompletion());
		if (src.getEtlJobName() != null)
			target.setEtlJobName(src.getEtlJobName());
		if (src.getEtlJobId() != null)
			target.setEtlJobId(src.getEtlJobId());
		if (src.getReportFormat() != null) {

			boolean formatChanged = target.getReportFormat() != null &&
					!target.getReportFormat().equals(src.getReportFormat());

			target.setReportFormat(src.getReportFormat());

			if (formatChanged) {
				target.setCustomizedHeaderColumns(null);
			}
		}
		if (src.getReportFormats() != null)
			target.setReportFormats(src.getReportFormats());
		if (src.getMaxAllowedRowCountForPdf() != null)
			target.setMaxAllowedRowCountForPdf(src.getMaxAllowedRowCountForPdf());
		if (src.getMaxAllowedRowCountForXLSX() != null)
			target.setMaxAllowedRowCountForXLSX(src.getMaxAllowedRowCountForXLSX());
		if (src.getXlsxRowsPerFileLimit() != null)
			target.setXlsxRowsPerFileLimit(src.getXlsxRowsPerFileLimit());
		if (src.getXlsxRowsPerSheetLimit() != null)
			target.setXlsxRowsPerSheetLimit(src.getXlsxRowsPerSheetLimit());
		if (src.getXlsxOverflowMode() != null)
			target.setXlsxOverflowMode(src.getXlsxOverflowMode());
		if (src.getReportFormat() != null) {
			switch (src.getReportFormat()) {
			case PDF:
				target.setMaxAllowedRowCountForPdf(src.getMaxAllowedRowCountForPdf());
				target.setMaxAllowedRowCountForXLSX(null);
				target.setXlsxRowsPerFileLimit(null);
				target.setXlsxRowsPerSheetLimit(null);
				target.setXlsxOverflowMode(null);
				break;
			case XLSX:
				target.setMaxAllowedRowCountForXLSX(src.getMaxAllowedRowCountForXLSX());
				target.setMaxAllowedRowCountForPdf(null);
				target.setXlsxRowsPerFileLimit(src.getXlsxRowsPerFileLimit());
				target.setXlsxRowsPerSheetLimit(src.getXlsxRowsPerSheetLimit());
				target.setXlsxOverflowMode(src.getXlsxOverflowMode());
				break;
			default:
				target.setMaxAllowedRowCountForPdf(null);
				target.setMaxAllowedRowCountForXLSX(null);
				target.setXlsxRowsPerFileLimit(null);
				target.setXlsxRowsPerSheetLimit(null);
				target.setXlsxOverflowMode(null);
				break;
			}
		}
		if(src.getCustomizedHeaderColumns()!=null)
			target.setCustomizedHeaderColumns(src.getCustomizedHeaderColumns());
	}

	public ReportSpec deepCopy(ReportSpec spec) {
		try {
			return objectMapper.readValue(objectMapper.writeValueAsString(spec), ReportSpec.class);
		} catch (Exception e) {
			throw new ServiceOperationException(ReportsConstants.ERR_REPORT_SPEC_DEEP_COPY_FAILED, e);
		}
	}

	public void saveReportHistory(String productName, ReportSpec spec, String reason) {
		try {
			ReportSpecHistory history = new ReportSpecHistory();
			history.setProductName(productName);
			history.setReportCode(spec.getReportCode());
			history.setVersion(spec.getVersion());
			history.setSnapshotJson(objectMapper.writeValueAsString(spec));
			history.setChangedAt(Instant.now());
			history.setChangeReason(reason);
			reportSpecHistoryRepository.save(history);
		} catch (JsonProcessingException ex) {
			throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_HISTORY_SERIALIZATION_FAILED, ex);
		} catch (DataAccessException ex) {
			throw ex; // handled by GlobalExceptionHandler
		} catch (Exception ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_REPORT_HISTORY_SAVE_FAILED, ex);
		}
	}

	public static boolean isReportSemanticChange(ReportSpec oldSpec, ReportSpec newSpec) {
		return !Objects.equals(oldSpec.getSourceCollection(), newSpec.getSourceCollection())
				|| !Objects.equals(oldSpec.getSourceCollections(), newSpec.getSourceCollections())
				|| !Objects.equals(oldSpec.getHeaderColumns(), newSpec.getHeaderColumns())
				|| !Objects.equals(oldSpec.getCustomizedHeaderColumns(), newSpec.getCustomizedHeaderColumns())
				|| !Objects.equals(oldSpec.getMultiCollectionHeaderColumns(), newSpec.getMultiCollectionHeaderColumns())
				|| !Objects.equals(oldSpec.getMultiCollectionCustomizedHeaderColumns(),
						newSpec.getMultiCollectionCustomizedHeaderColumns())
				|| !Objects.equals(oldSpec.getSensitiveColumns(), newSpec.getSensitiveColumns())
				|| !Objects.equals(oldSpec.getMultiCollectionSensitiveColumns(),
						newSpec.getMultiCollectionSensitiveColumns())
				|| !Objects.equals(oldSpec.getAggregationTypeConfig(), newSpec.getAggregationTypeConfig())
//				|| !Objects.equals(oldSpec.getTransactionRules(), newSpec.getTransactionRules())
				|| !Objects.equals(oldSpec.getReportType(), newSpec.getReportType())
				|| !Objects.equals(oldSpec.getTemplateCode(), newSpec.getTemplateCode())
				|| !Objects.equals(oldSpec.getHtmlTemplateCode(), newSpec.getHtmlTemplateCode())
				|| !Objects.equals(oldSpec.getEtlEnabled(), newSpec.getEtlEnabled())
				|| !Objects.equals(oldSpec.getTriggerReportOnEtlCompletion(),
						newSpec.getTriggerReportOnEtlCompletion())
				|| !Objects.equals(oldSpec.getEtlJobName(), newSpec.getEtlJobName());
	}

	private ReportSpec findActiveReportByCode(String reportCode) {

		ReportsConfiguration config = reportsConfigurationRepository.findByReportCode(reportCode).orElse(null);

		if (config == null || config.getReportSpecifications() == null) {
			return null;
		}

		return config.getReportSpecifications().stream().filter(spec -> reportCode.equals(spec.getReportCode()))
				.findFirst().orElse(null);
	}

	public ReportSpecHistory findHistory(String reportCode, Integer version) {

		return reportSpecHistoryRepository.findByReportCodeAndVersion(reportCode, version).orElse(null);
	}

	private void saveReportHistory(ReportSpec spec, String reason) {

		try {
			ReportSpecHistory history = new ReportSpecHistory();

			history.setReportCode(spec.getReportCode());
			history.setVersion(spec.getVersion());
			history.setSnapshotJson(objectMapper.writeValueAsString(spec));
			history.setChangedAt(Instant.now());
			history.setChangeReason(reason);
			reportSpecHistoryRepository.save(history);
		} catch (JsonProcessingException ex) {
			throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_HISTORY_SERIALIZATION_FAILED, ex);
		} catch (DataAccessException ex) {
			throw ex; // handled by GlobalExceptionHandler
		} catch (Exception ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_REPORT_HISTORY_SAVE_FAILED, ex);
		}
	}

	public ReportsConfiguration findConfigByReportCode(String reportCode) {
		return reportsConfigurationRepository.findByReportCode(reportCode).orElse(null);
	}

	public void copyNonNullProperties(Object src, Object target) {
		BeanUtils.copyProperties(src, target, getNullPropertyNames(src));
	}

	private String[] getNullPropertyNames(Object source) {
		final BeanWrapper src = new BeanWrapperImpl(source);
		java.beans.PropertyDescriptor[] pds = src.getPropertyDescriptors();

		Set<String> emptyNames = new HashSet<>();
		for (java.beans.PropertyDescriptor pd : pds) {
			Object srcValue = src.getPropertyValue(pd.getName());
			if (srcValue == null)
				emptyNames.add(pd.getName());
		}
		return emptyNames.toArray(new String[0]);
	}

	public ReportsConfiguration findByProduct(String productName) {
		ReportsConfiguration config = reportsConfigurationRepository.findByProductName(productName).orElse(null);

		if (config == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_CONFIG_NOT_FOUND + productName);
		}
		return config;
	}
}
