package com.railcab.reports.setup.reportsconfig.service;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.configuration.cache.CacheNames;
import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.dto.ReportFormatInfoDTO;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.exceptions.ConflictException;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.DuplicateConfigException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.setup.reportsconfig.service.ReportConfigurationServiceHelperImpl;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import com.railcab.reports.util.security.SecurityContextUtil;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.request.ReportSpecDateRangeSpecification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportsConfigurationServiceImpl implements ReportsConfigurationService {

	private static final ReportSpecDateRangeSpecification REPORT_SPEC_DATE_RANGE_SPEC =
			new ReportSpecDateRangeSpecification();

	private final ReportsConfigurationRepository reportsConfigurationRepository;
	private final com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository systemConfigurationRepository;
	private final ObjectMapper objectMapper;
	private final ReportConfigurationServiceHelperImpl reportHelper;

	private final ReportRedisService redisService;
	private final ArchivalLookupService archivalLookupService;
	private final ArchivalRetrievalService archivalRetrievalService;
	private final ArchivalCorrectionService archivalCorrectionService;
	private final ReportAccessScopeService reportAccessScopeService;
	private final com.railcab.reports.htmltemplate.application.HtmlTemplateSelectionValidator htmlTemplateSelectionValidator;

	// Autosave
	@Transactional
	@Caching(evict = {
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_ID, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_PRODUCT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_PAGE, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_SPEC_BY_PRODUCT_OUTPUT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_FORMATS_BY_PRODUCT, allEntries = true)
	})
    public ReportsConfiguration createOrUpdateReportConfiguration(ReportsConfiguration config, boolean autoSave) {
        String username = SecurityContextUtil.currentUserIdOrThrow();
        htmlTemplateSelectionValidator.validate(config.getReportSpecifications());

        ReportsConfiguration existing = reportsConfigurationRepository.findByProductNameAndReportCode(
                config.getProductName(), config.getReportSpecifications().get(0).getReportCode()).orElse(null);
        if (config.getReportSpecifications() != null) {
            config.getReportSpecifications().get(0).setReportType(ReportTypeEnum.GENERAL);
            config.getReportSpecifications().forEach(spec -> {
                if (spec.getReportCode() == null || spec.getReportCode().isBlank()) {
                    spec.setReportCode(config.getProductName() + "_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
                }
                if (spec.getVersion() == null) {
                    spec.setVersion(ReportsConstants.DEFAULT_VERSION);
                }
                spec.setReportType(ReportTypeEnum.GENERAL);
                spec.ensureCron();
            });
            config.getReportSpecifications().forEach(ReportSpec::ensureCron);
        }
        ReportsConfiguration saved;
        if (existing != null) {
            if (!autoSave && Boolean.FALSE.equals(existing.getIsDeleted())) {
                throw new DuplicateConfigException(
                    ReportsConstants.ERR_REPORT_CONFIG_ALREADY_EXISTS + config.getProductName());
            }
            config.setId(existing.getId());
            config.setCreatedAt(existing.getCreatedAt());
            config.setCreatedBy(username);
            config.setActive(false);
            saved = reportsConfigurationRepository.save(config);
        } else {
            config.setActive(!autoSave);
            config.setIsDeleted(false);
            config.setCreatedAt(Instant.now());
            config.setCreatedBy(username);
            config.setVersion(ReportsConstants.DEFAULT_VERSION);
            saved = reportsConfigurationRepository.save(config);
        }
        try {
            redisService.create(ReportsConstants.COLLECTION_REPORTS_CONFIG, saved, saved.getId());
        } catch (Exception e) {
            log.warn("Redis unavailable. Mongo saved successfully.");
        }
        return saved;
    }
	@Transactional
	@Caching(evict = {
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_ID, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_PRODUCT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_PAGE, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_SPEC_BY_PRODUCT_OUTPUT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_FORMATS_BY_PRODUCT, allEntries = true)
	})
	public ReportsConfiguration updateReportConfiguration(String id, ReportsConfiguration updatedConfig) {
		String username = SecurityContextUtil.currentUserIdOrThrow();

		if (!StringUtils.hasText(id)) {
			throw new BadRequestException(ReportsConstants.ERR_REPORT_CONFIG_ID_REQUIRED,
					ReportsConstants.USER_CODE_GENERATION_ERROR);
		}

		if (updatedConfig == null) {
			throw new BadRequestException(ReportsConstants.ERR_UPDATED_CONFIG_NULL,
					ReportsConstants.USER_CODE_GENERATION_ERROR);
		}
		ReportsConfiguration existing = reportsConfigurationRepository.findByIdNotDeleted(id).orElse(null);

		if (existing == null) {
			ReportsConfiguration correctedArchived = createArchivedReportsConfigCorrectionIfExists(id, updatedConfig,
					username);
			if (correctedArchived != null) {
				return correctedArchived;
			}
			throw new DataNotFoundException(ReportsConstants.REPORTSCONFIGURATION_NOT_FOUND_WITH_ID + id);
		}

		if (!Objects.equals(existing.getProductName(), updatedConfig.getProductName())) {

			throw new BadRequestException(ReportsConstants.PRODUCT_NAME_CANNOT_BE_MODIFIED,
					ReportsConstants.USER_CODE_GENERATION_ERROR);
		}

		if (updatedConfig.getReportSpecifications() == null || updatedConfig.getReportSpecifications().isEmpty()) {

			throw new BadRequestException(ReportsConstants.ERR_REPORT_SPEC_REQUIRED_FOR_UPDATE,
					ReportsConstants.USER_CODE_GENERATION_ERROR);
		}
		validateDateRanges(updatedConfig.getReportSpecifications());
		validateRowLimitOverrides(existing.getProductName(), updatedConfig.getReportSpecifications());
		htmlTemplateSelectionValidator.validate(updatedConfig.getReportSpecifications());


		Map<String, ReportSpec> existingByCode = new HashMap<>();

		if (existing.getReportSpecifications() != null) {
			for (ReportSpec s : existing.getReportSpecifications()) {
				if (s != null && StringUtils.hasText(s.getReportCode())) {
					existingByCode.put(s.getReportCode(), s);
				}
			}
		}

		List<ReportSpec> merged = new ArrayList<>();
		Set<String> finalFileNames = new HashSet<>();

		for (ReportSpec incoming : updatedConfig.getReportSpecifications()) {

			if (incoming == null)
				continue;

			if (!StringUtils.hasText(incoming.getOutputFileName())) {
				throw new BadRequestException(ReportsConstants.ERR_OUTPUT_FILE_NAME_REQUIRED,
						ReportsConstants.USER_CODE_GENERATION_ERROR);
			}

			if (!finalFileNames.add(incoming.getOutputFileName())) {
				throw new ConflictException(
						ReportsConstants.ERR_DUPLICATE_OUTPUT_FILE_NAME + incoming.getOutputFileName());
			}

			if (!StringUtils.hasText(incoming.getReportCode())) {
				incoming.setReportCode(reportHelper.generate(existing.getProductName(), incoming.getOutputFileName()));
			}

			ReportSpec current = existingByCode.get(incoming.getReportCode());

			if (current == null) {

				ReportSpec newSpec = reportHelper.normalizeNewReportSpec(existing.getProductName(), incoming);

				newSpec.ensureCron();
				merged.add(newSpec);
				continue;
			}

			if (!reportAccessScopeService.canAccess(current)) {
				throw new AccessDeniedException("User is not allowed to update this report");
			}

			ReportSpec before = reportHelper.deepCopy(current);

			reportHelper.applyUpdatableFields(incoming, current);

			boolean semanticChange = ReportConfigurationServiceHelperImpl.isReportSemanticChange(before, current);

			if (semanticChange) {

				reportHelper.saveReportHistory(existing.getProductName(), before, ReportsConstants.MSG_SEMANTIC_UPDATE);

				int newVersion = before.getVersion() == null ? ReportsConstants.DEFAULT_VERSION
						: before.getVersion() + 1;

				current.setVersion(newVersion);
				current.setUpdatedAt(Instant.now());
				current.setUpdatedBy(username);

			} else {
				current.setVersion(before.getVersion());
			}

			current.ensureCron();
			merged.add(current);
		}

		existing.setReportSpecifications(merged);
		existing.setUpdatedAt(Instant.now());
		existing.setUpdatedBy(username);
		existing.setIsDeleted(false);
		existing.setActive(true);
		existing.setVersion(
				existing.getVersion() == null ? ReportsConstants.DEFAULT_VERSION : existing.getVersion() + 1);

		try {


			ReportsConfiguration updated = reportsConfigurationRepository.update(existing);


			try {
				redisService.update(ReportsConstants.COLLECTION_REPORTS_CONFIG, updated, updated.getId());
			} catch (Exception e) {
				log.warn("Redis unavailable. Mongo updated successfully.");
			}

			return updated;

		} catch (Exception ex) {

			throw new ServiceOperationException(
					ReportsConstants.ERR_UPDATE_REPORT_CONFIG_FAILED + existing.getProductName(), ex);
		}
	}

	private ReportsConfiguration createArchivedReportsConfigCorrectionIfExists(String id,
			ReportsConfiguration updatedConfig, String username) {
		ArchivalRetrieveResponse archived = archivalRetrievalService.retrieveById(ReportsConstants.COLLECTION_REPORTS_CONFIG,
				id);
		if (archived == null || archived.getTier() == ArchivalTier.NOT_FOUND || archived.getTier() == ArchivalTier.HOT) {
			return null;
		}

		Map<String, Object> correctedFields = objectMapper.convertValue(updatedConfig, Map.class);
		correctedFields.entrySet().removeIf(e -> e.getValue() == null);
		correctedFields.remove(ReportsConstants.ID);
		correctedFields.remove("id");

		if (correctedFields.isEmpty()) {
			throw new IllegalArgumentException("No correction fields provided for archived report configuration");
		}

		ArchivalCorrectionRequest request = new ArchivalCorrectionRequest();
		request.setCollectionName(ReportsConstants.COLLECTION_REPORTS_CONFIG);
		request.setId(id);
		request.setCorrectedFields(correctedFields);
		request.setReason("Archived reports configuration correction via update API");

		archivalCorrectionService.createCorrection(request, username);
		return archivalLookupService.findByIdWithFallback(ReportsConstants.COLLECTION_REPORTS_CONFIG, id,
				ReportsConfiguration.class);
	}

	private void validateDateRanges(List<ReportSpec> specs) {
		if (specs == null) {
			return;
		}
		for (ReportSpec spec : specs) {
			java.util.Optional<ValidationFailure> failure = REPORT_SPEC_DATE_RANGE_SPEC.validate(spec);
			if (failure.isPresent()) {
				throw new BadRequestException(failure.get().message(), failure.get().code());
			}
		}
	}

	private void validateRowLimitOverrides(String productName, List<ReportSpec> specs) {
		if (!StringUtils.hasText(productName) || specs == null || specs.isEmpty()) {
			return;
		}
		List<SystemConfiguration> configs = systemConfigurationRepository.findAllByProductNameNotDeleted(productName);
		if (configs == null || configs.isEmpty()) {
			return;
		}
		SystemConfiguration systemConfig = configs.get(0);
		specs.stream().filter(Objects::nonNull)
				.forEach(spec -> ReportRowLimitResolver.validateOverrides(spec, systemConfig));
	}

	public ReportsConfiguration getReportConfigurationById(String id) {

		if (!StringUtils.hasText(id)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_CONFIG_ID_EMPTY);
		}

		ReportsConfiguration config = null;


		try {
			config = redisService.getById(ReportsConstants.COLLECTION_REPORTS_CONFIG, id, ReportsConfiguration.class);
		} catch (Exception e) {
			log.warn("Redis unavailable. Falling back to Mongo.");
		}


		if (config == null) {

			config = reportsConfigurationRepository.findByIdNotDeleted(id).orElse(null);

			if (config == null) {
				config = archivalLookupService.findByIdWithFallback(
						ReportsConstants.COLLECTION_REPORTS_CONFIG,
						id,
						ReportsConfiguration.class);
			}

			if (config == null) {
				throw new ResourceNotFoundException(ReportsConstants.ERR_REPORT_CONFIG_NOT_FOUND_FOR_ID + id);
			}

			//  Write Back to Redis (Cache Warm-up)
			try {
				redisService.create(ReportsConstants.COLLECTION_REPORTS_CONFIG, config, config.getId());
			} catch (Exception e) {
				log.warn("Mongo fetched but Redis write failed.");
			}
		}

		// Apply Existing Filter Logic
		if (config.getReportSpecifications() != null) {

			List<ReportSpec> activeSpecs = config.getReportSpecifications().stream()
					.filter(spec -> spec != null && !Boolean.TRUE.equals(spec.getDeleted()))
					.collect(Collectors.toList());

			config.setReportSpecifications(activeSpecs);
		}

		return reportAccessScopeService.filterConfiguration(config);
	}

	@Transactional
	@Caching(evict = {
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_ID, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_PRODUCT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_PAGE, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_SPEC_BY_PRODUCT_OUTPUT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_FORMATS_BY_PRODUCT, allEntries = true)
	})
	public boolean deleteConfigById(String id) {
		String username = SecurityContextUtil.currentUserIdOrThrow();

		if (!StringUtils.hasText(id)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_CONFIG_ID_EMPTY);
		}

		try {

			ReportsConfiguration existing = reportsConfigurationRepository.findByIdNotDeleted(id).orElse(null);

			if (existing == null) {
				log.warn(ReportsConstants.LOG_REPORT_CONFIG_NOT_FOUND_DELETED, id);
				return false;
			}

			// SOFT DELETE (Mongo)
			existing.setIsDeleted(true);
			existing.setDeletedAt(Instant.now());
			existing.setDeletedBy(username);
			existing.setActive(false);
			existing.setDeprecated(true);

		if (existing.getReportSpecifications() != null) {
			boolean hasInaccessibleSpec = existing.getReportSpecifications().stream()
					.anyMatch(spec -> spec != null && !reportAccessScopeService.canAccess(spec));
			if (hasInaccessibleSpec) {
				throw new AccessDeniedException("User is not allowed to delete this report configuration");
			}

			existing.getReportSpecifications().forEach(spec -> {
					spec.setActive(false);
					spec.setDeprecated(true);
					spec.setDeleted(true);
					spec.setDeletedAt(Instant.now());
					spec.setDeletedBy(username);
				});
			}

			// Update Mongo
			reportsConfigurationRepository.update(existing);

			// DELETE FROM REDIS
			try {
				redisService.delete(ReportsConstants.COLLECTION_REPORTS_CONFIG, id, ReportsConfiguration.class);
			} catch (Exception e) {
				log.warn("Redis unavailable. Mongo deleted successfully.");
			}

			log.info(ReportsConstants.LOG_REPORT_CONFIG_SOFT_DELETED, id);

			return true;

		} catch (DataAccessException dae) {

			throw new ServiceOperationException(ReportsConstants.ERR_DB_DELETE_REPORT_CONFIG, dae);

		} catch (Exception ex) {

			throw new ServiceOperationException(ReportsConstants.ERR_UNEXPECTED_DELETE_REPORT_CONFIG, ex);
		}
	}

	public Page<ReportsConfiguration> getAllReportConfigurations(Pageable pageable) {

		if (pageable == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_PAGEABLE_NULL);
		}

		try {

			List<ReportsConfiguration> allConfigs = reportsConfigurationRepository.findAllNotDeleted();

			if (allConfigs == null || allConfigs.isEmpty()) {
				return Page.empty(pageable);
			}

			List<ReportsConfiguration> accessibleConfigs = allConfigs.stream()
					.map(reportAccessScopeService::filterConfiguration)
					.filter(config -> config.getReportSpecifications() != null && !config.getReportSpecifications().isEmpty())
					.collect(Collectors.toList());

			// Warm up Redis for each record
			for (ReportsConfiguration config : accessibleConfigs) {
				try {
					redisService.create(ReportsConstants.COLLECTION_REPORTS_CONFIG, config, config.getId());
				} catch (Exception e) {
					log.warn("Redis warm-up failed for id: " + config.getId());
				}
			}

			int start = (int) pageable.getOffset();

			if (start >= accessibleConfigs.size()) {
				return Page.empty(pageable);
			}

			int end = Math.min(start + pageable.getPageSize(), accessibleConfigs.size());

			List<ReportsConfiguration> pageContent = accessibleConfigs.subList(start, end);

			return new PageImpl<>(pageContent, pageable, accessibleConfigs.size());

		} catch (DataAccessException ex) {

			throw new ServiceOperationException(ReportsConstants.ERR_DB_FETCH_REPORT_CONFIGS, ex);

		} catch (Exception ex) {

			throw new ServiceOperationException(ReportsConstants.ERR_UNEXPECTED_FETCH_REPORT_CONFIGS, ex);
		}
	}

	@Cacheable(cacheNames = CacheNames.REPORT_FORMATS_BY_PRODUCT, key = "T(com.railcab.reports.tenant.TenantContext).requireTenantId() + ':' + #productName", unless = "#result == null")
	public List<ReportFormatInfoDTO> getReportFormats(String productName) {
		if (!StringUtils.hasText(productName)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_PRODUCT_NAME_EMPTY);
		}
		try {
			List<SystemConfiguration> configs = systemConfigurationRepository.findAllByProductNameNotDeleted(productName);
			Set<ReportFormatEnum> formats = EnumSet.noneOf(ReportFormatEnum.class);
			Set<ReportTypeEnum> types = EnumSet.noneOf(ReportTypeEnum.class);
			if (configs != null && !configs.isEmpty()) {
				configs.stream().map(SystemConfiguration::getReportFormat).filter(Objects::nonNull)
						.flatMap(List::stream).forEach(formats::add);
				configs.stream().map(SystemConfiguration::getReportType).filter(Objects::nonNull).flatMap(List::stream)
						.forEach(types::add);
			}
			Integer maxPdfHeaders = null;
			Long maxPdfRows = null;

			Integer maxXlsxHeaders = null;
			Long maxXlsxRows = null;
			Long xlsxRowsPerFileLimit = null;
			Long xlsxRowsPerSheetLimit = null;
			List<EnumHelper.XlsxOverflowMode> xlsxOverflowMode = null;
			if (formats.contains(ReportFormatEnum.PDF)) {
				maxPdfHeaders = configs.get(0).getMaxAllowedHeaderCountForPdf();
				maxPdfRows = configs.get(0).getMaxAllowedRowCountForPdf();
			}
			if (formats.contains(ReportFormatEnum.XLSX)) {
				maxXlsxHeaders = configs.get(0).getMaxAllowedHeaderCountForXLSX();
				maxXlsxRows = configs.get(0).getMaxAllowedRowCountForXLSX();
				xlsxRowsPerFileLimit = configs.get(0).getXlsxRowsPerFileLimit();
				xlsxRowsPerSheetLimit = configs.get(0).getXlsxRowsPerSheetLimit();
				xlsxOverflowMode = configs.get(0).getXlsxOverflowMode();
			}
			return List.of(new ReportFormatInfoDTO(productName, List.copyOf(formats), List.copyOf(types), maxPdfHeaders,
					maxPdfRows, maxXlsxHeaders, maxXlsxRows, xlsxRowsPerFileLimit, xlsxRowsPerSheetLimit,
					xlsxOverflowMode));
		} catch (DataAccessException ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_DB_FETCH_REPORT_FORMATS + productName, ex);
		} catch (Exception ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_UNEXPECTED_FETCH_REPORT_FORMATS + productName, ex);
		}
	}

	@Override
	@Transactional
	@Caching(evict = {
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_ID, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_PRODUCT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_PAGE, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_SPEC_BY_PRODUCT_OUTPUT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_FORMATS_BY_PRODUCT, allEntries = true)
	})
	public ReportSpec rollbackReport(String reportCode, Integer targetVersion) {
		String username = SecurityContextUtil.currentUserIdOrThrow();
		if (!StringUtils.hasText(reportCode)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_REPORT_CODE_EMPTY);
		}
		if (targetVersion == null || targetVersion <= 0) {
			throw new IllegalArgumentException(ReportsConstants.ERR_TARGET_VERSION_INVALID);
		}
		ReportsConfiguration config = reportHelper.findConfigByReportCode(reportCode);
		if (config == null || config.getReportSpecifications() == null) {
			throw new DataNotFoundException(ReportsConstants.ERR_REPORT_CONFIG_NOT_FOUND_FOR_CODE + reportCode);
		}
		ReportSpec current = config.getReportSpecifications().stream().filter(s -> reportCode.equals(s.getReportCode()))
				.findFirst().orElseThrow(
						() -> new DataNotFoundException(ReportsConstants.ERR_ACTIVE_REPORT_NOT_FOUND + reportCode));
		ReportSpecHistory history = reportHelper.findHistory(reportCode, targetVersion);
		if (history == null) {
			throw new DataNotFoundException(ReportsConstants.ERR_REPORT_HISTORY_NOT_FOUND + reportCode);
		}
		ReportSpec restored;
		try {
			restored = objectMapper.readValue(history.getSnapshotJson(), ReportSpec.class);
		} catch (IOException ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_DESERIALIZE_REPORT_SNAPSHOT + reportCode, ex);
		}
		reportHelper.saveReportHistory(config.getProductName(), reportHelper.deepCopy(current),
				ReportsConstants.MSG_ROLLBACK_TO_VERSION + targetVersion);
		restored.setReportCode(current.getReportCode());
		restored.setOutputFileName(current.getOutputFileName());
		restored.setLastExecutedAt(current.getLastExecutedAt());
		restored.setTotalRuns(current.getTotalRuns());
		restored.setSuccessCount(current.getSuccessCount());
		restored.setSuccessRate(current.getSuccessRate());
		int newVersion = current.getVersion() == null ? ReportsConstants.DEFAULT_VERSION : current.getVersion() + 1;
		restored.setVersion(newVersion);
		restored.setUpdatedAt(Instant.now());
		restored.setUpdatedBy(username);
		boolean replaced = false;
		List<ReportSpec> specs = config.getReportSpecifications();
		for (int i = 0; i < specs.size(); i++) {
			if (reportCode.equals(specs.get(i).getReportCode())) {
				specs.set(i, restored);
				replaced = true;
				break;
			}
		}
		if (!replaced) {
			throw new IllegalStateException(ReportsConstants.ERR_REPLACE_REPORTSPEC_FAILED + reportCode);
		}
		try {
			config.setUpdatedAt(Instant.now());
			config.setUpdatedBy(username);
			ReportsConfiguration updated = reportsConfigurationRepository.update(config);
			return updated.getReportSpecifications().stream().filter(s -> reportCode.equals(s.getReportCode()))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException(ReportsConstants.ERR_ROLLED_BACK_REPORT_NOT_FOUND));
		} catch (DataAccessException ex) {
			throw new ServiceOperationException(ReportsConstants.ERR_DB_ROLLBACK_REPORT + reportCode, ex);
		}
	}

	@Override
	@Transactional
	@Caching(evict = {
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_ID, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_BY_PRODUCT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_CONFIG_PAGE, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_SPEC_BY_PRODUCT_OUTPUT, allEntries = true),
			@CacheEvict(cacheNames = CacheNames.REPORT_FORMATS_BY_PRODUCT, allEntries = true)
	})
	public ReportSpec deleteReportSpec(String productName, String reportCode) {
		String username = SecurityContextUtil.currentUserIdOrThrow();

		ReportsConfiguration config = reportHelper.findByProduct(productName);

		ReportSpec spec = config.getReportSpecifications().stream().filter(r -> reportCode.equals(r.getReportCode()))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException(ReportsConstants.ERR_REPORT_NOT_FOUND + reportCode));

		if (!reportAccessScopeService.canAccess(spec)) {
			throw new AccessDeniedException("User is not allowed to delete this report");
		}

		if (Boolean.TRUE.equals(spec.getDeleted())) {
			throw new IllegalStateException(ReportsConstants.ERR_REPORT_ALREADY_DELETED);
		}

		// Save history
		reportHelper.saveReportHistory(productName, spec, ReportsConstants.MSG_REPORT_DELETED);

		// Soft delete spec
		spec.setActive(false);
		spec.setDeleted(true);
		spec.setDeletedAt(Instant.now());
		spec.setDeletedBy(username);

		// Update Mongo (parent document)
		ReportsConfiguration updated = reportsConfigurationRepository.update(config);

		// Update Redis (parent config updated)
		try {
			redisService.update(ReportsConstants.COLLECTION_REPORTS_CONFIG, updated, updated.getId());
		} catch (Exception e) {
			log.warn("Redis unavailable. Mongo updated successfully.");
		}

		return spec;
	}

	@Override
	@Cacheable(cacheNames = CacheNames.REPORT_CONFIG_BY_PRODUCT, key = "T(com.railcab.reports.tenant.TenantContext).requireTenantId() + ':' + #productName", unless = "#result == null")
	public ReportsConfiguration getConfigByProductName(String productName) {

		if (!StringUtils.hasText(productName)) {
			return null;
		}
		try {
			return reportsConfigurationRepository.findByProductNameActive(productName).orElse(null);
		} catch (DataAccessException ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_DB_ERROR, productName, ex);
			throw ex;
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_UNEXPECTED, productName, ex);
			throw new ServiceOperationException(
					ReportsConstants.FAILED_TO_FETCH_CUSTOMFIELDCONFIG_FOR_PRODUCT + productName, ex);
		}
	}


}
