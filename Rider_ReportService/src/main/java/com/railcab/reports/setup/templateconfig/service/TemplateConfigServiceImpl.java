package com.railcab.reports.setup.templateconfig.service;

import java.io.IOException;

import java.time.Instant;

import java.util.ArrayList;

import java.util.Iterator;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import com.railcab.reports.setup.customfield.model.CustomFieldConfig;

import org.springframework.beans.BeanUtils;

import org.springframework.dao.DataAccessException;

import org.springframework.dao.DuplicateKeyException;

import org.springframework.data.domain.Page;

import org.springframework.data.domain.PageImpl;

import org.springframework.data.domain.Pageable;


import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;

import com.railcab.reports.constants.ReportsConstants;

import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigHistoryRepository;

import com.railcab.reports.exceptions.DataNotFoundException;

import com.railcab.reports.exceptions.DuplicateConfigException;

import com.railcab.reports.exceptions.ResourceNotFoundException;

import com.railcab.reports.exceptions.ServiceOperationException;

import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationRollbackException;

import com.railcab.reports.setup.templateconfig.exception.TemplateConfigCreateException;

import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;

import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import com.railcab.reports.generation.reportformats.pdf.PdfGenerator;

import com.railcab.reports.execution.ReportRedisService;

import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;

import com.railcab.reports.setup.templateconfig.service.TemplateConfigServiceHelperImpl;
import com.railcab.reports.util.security.SecurityContextUtil;

import com.railcab.reports.generation.reportformats.xlsx.XLSXGenerator;

import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.htmltemplate.application.HtmlTemplateCheck;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateAuditTrail;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.PageSetup;
import com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;

import lombok.RequiredArgsConstructor;

import lombok.extern.slf4j.Slf4j;

@Service

@Slf4j

@RequiredArgsConstructor
@Transactional(readOnly = true)

public class TemplateConfigServiceImpl implements TemplateConfigService {

    private final TemplateConfigRepository templateConfigRepository;

    private final TemplateConfigHistoryRepository templateConfigHistoryRepository;

    private final ObjectMapper mapper;

    private final TemplateConfigServiceHelperImpl templateConfigServiceHelperImpl;

    private final PdfGenerator pdfGenerator;

    private final ReportRedisService redisService;

    private final ArchivalLookupService archivalLookupService;
    private final ArchivalRetrievalService archivalRetrievalService;
    private final ArchivalCorrectionService archivalCorrectionService;

    private final HtmlTemplateApplicationService htmlTemplates;
    private final HtmlTemplateAuditTrail htmlTemplateAuditTrail;
    private final java.time.Clock clock;

    @Override

    @Transactional
    public TemplateConfig create(TemplateConfig template) {
        String username = SecurityContextUtil.currentUserIdOrThrow();

        if (template == null) {

            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_NULL);

        }
        if (template.isHtmlTemplate()) {
            throw new TemplateKindMismatchException(HtmlTemplateConstants.MSG_KIND_MISMATCH_CREATE);
        }
        clearHtmlFields(template);
        return persistNew(template, username);
    }

    /** Duplicate check, code, version and flags, save, cache: the part of create shared by both template kinds. */
    private TemplateConfig persistNew(TemplateConfig template, String username) {

        if (!StringUtils.hasText(template.getProductName()) || !StringUtils.hasText(template.getTemplateName())

                || template.getReportFormat() == null) {

            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_MANDATORY_FIELDS);

        }

        TemplateConfig existing = templateConfigRepository.findByProductNameTemplateNameReportFormatNotDeleted(
                template.getProductName(), template.getTemplateName(), template.getReportFormat()).orElse(null);

        if (existing != null && Boolean.FALSE.equals(existing.getIsDeleted())) {

            throw new DuplicateConfigException(ReportsConstants.ERR_TEMPLATE_ALREADY_EXISTS + template.getProductName()

                    + ReportsConstants.SEPARATOR_COMMA + ReportsConstants.FIELD_TEMPLATE_NAME

                    + ReportsConstants.SEPARATOR_EQUALS + template.getTemplateName() + ReportsConstants.SEPARATOR_COMMA

                    + ReportsConstants.FIELD_REPORT_FORMAT + ReportsConstants.SEPARATOR_EQUALS

                    + template.getReportFormat());

        }

        try {

            template.setTemplateCode(

                    TemplateConfigServiceHelperImpl.generate(template.getProductName(), template.getTemplateName()));

            template.setVersion(ReportsConstants.DEFAULT_VERSION);

            template.setActive(true);

            template.setDeprecated(false);

            template.setIsDeleted(false);

            template.setCreatedAt(Instant.now());

            template.setCreatedBy(username);

            // Save

            TemplateConfig saved = templateConfigRepository.create(template);

            // Save in Redis

            try {

                redisService.create(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, saved, saved.getId());

            } catch (Exception e) {

                log.warn("Redis unavailable. Mongo saved successfully.");

            }

            return saved;

        } catch (DuplicateKeyException e) {

            throw new DuplicateConfigException(ReportsConstants.ERR_TEMPLATE_ALREADY_EXISTS + template.getProductName()

                    + ReportsConstants.SEPARATOR_COMMA + ReportsConstants.FIELD_TEMPLATE_NAME

                    + ReportsConstants.SEPARATOR_EQUALS + template.getTemplateName() + ReportsConstants.SEPARATOR_COMMA

                    + ReportsConstants.FIELD_REPORT_FORMAT + ReportsConstants.SEPARATOR_EQUALS

                    + template.getReportFormat());

        } catch (Exception e) {

            throw new TemplateConfigCreateException(ReportsConstants.ERR_TEMPLATE_CREATE_FAILED, e);

        }

    }

    @Override

    public TemplateConfig getById(String id) {

        if (!StringUtils.hasText(id)) {

            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_ID_REQUIRED);

        }

        // ALWAYS fetch from source of truth

        TemplateConfig config = templateConfigRepository.findByIdNotDeleted(id).orElse(null);

        if (config == null) {
            config = archivalLookupService.findByIdWithFallback(
                    ReportsConstants.COLLECTION_TEMPLATE_CONFIG,
                    id,
                    TemplateConfig.class);
        }

        if (config == null) {

            throw new ResourceNotFoundException(

                    ReportsConstants.ERR_TEMPLATE_NOT_FOUND_FOR_ID + id

            );

        }

        try {

            String key = config.getId();

            redisService.delete(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, key, TemplateConfig.class);

            redisService.create(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, config, key);

        } catch (Exception e) {

            log.warn("Redis sync failed. Mongo remains source of truth.", e);

        }

        log.info("Fetched latest template from Mongo. id: {}, version: {}",

                config.getId(), config.getVersion());

        return config;

    }


    @Override

    public Page<TemplateConfig> getAll(Pageable pageable) {

        if (pageable == null) {

            throw new IllegalArgumentException(ReportsConstants.ERR_PAGEABLE_NULL);

        }

        List<TemplateConfig> content = templateConfigRepository.findAllNotDeleted();

        if (content.isEmpty()) {

            throw new DataNotFoundException(ReportsConstants.NO_TEMPLATECONFIG_RECORDS_FOUND);

        }

        int start = (int) pageable.getOffset();

        int end = Math.min(start + pageable.getPageSize(), content.size());

        List<TemplateConfig> pageContent = content.subList(start, end).stream().map(this::withoutHtmlBody).toList();

        return new PageImpl<>(pageContent, pageable, content.size());

    }

    @Override

    @Transactional
    public TemplateConfig update(TemplateConfig updatedSpec) {
        String username = SecurityContextUtil.currentUserIdOrThrow();

        if (updatedSpec.isHtmlTemplate() || StringUtils.hasText(updatedSpec.getHtmlBody())) {
            throw new TemplateKindMismatchException(HtmlTemplateConstants.MSG_KIND_MISMATCH_UPDATE);
        }

        TemplateConfig existing = templateConfigRepository.findById(updatedSpec.getId()).orElse(null);
        if (existing != null && existing.isHtmlTemplate()) {
            throw new TemplateKindMismatchException(HtmlTemplateConstants.MSG_KIND_MISMATCH_UPDATE);
        }
        clearHtmlFields(updatedSpec);

        if (existing == null) {
            TemplateConfig correctedArchived = createArchivedTemplateCorrectionIfExists(updatedSpec, username);
            if (correctedArchived != null) {
                return correctedArchived;
            }

            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_NOT_FOUND_FOR_ID + updatedSpec.getId());

        }

        if (!existing.getProductName().equals(updatedSpec.getProductName())) {

            throw new IllegalArgumentException(ReportsConstants.PRODUCT_NAME_CANNOT_BE_MODIFIED);

        }

        boolean semanticChange = templateConfigServiceHelperImpl.isTemplateSemanticChange(existing, updatedSpec);

        if (semanticChange) {

            templateConfigServiceHelperImpl.saveTemplateHistory(existing,

                    ReportsConstants.MSG_TEMPLATE_SEMANTIC_CHANGE);

            int newVersion = existing.getVersion() == null

                    ? ReportsConstants.DEFAULT_VERSION

                    : existing.getVersion() + 1;

            existing.setVersion(newVersion);

            existing.setUpdatedAt(Instant.now());

            existing.setUpdatedBy(username);

        }

        BeanUtils.copyProperties(updatedSpec, existing,

                ReportsConstants.FIELD_ID,

                ReportsConstants.FIELD_PRODUCT_NAME,

                ReportsConstants.FIELD_TEMPLATE_NAME,

                ReportsConstants.FIELD_VERSION,

                ReportsConstants.FIELD_CREATED_AT);

        if (updatedSpec.getHeaderBgColor() != null) {

            existing.setHeaderBgColor(updatedSpec.getHeaderBgColor());

        }

        if (updatedSpec.getBorderColor() != null) {

            existing.setBorderColor(updatedSpec.getBorderColor());

        }

        if (updatedSpec.getRowStripColor() != null) {

            existing.setRowStripColor(updatedSpec.getRowStripColor());

        }

        if (updatedSpec.getXlsheaderBgColor() != null) {

            existing.setXlsheaderBgColor(updatedSpec.getXlsheaderBgColor());

        }

        existing.setUpdatedAt(Instant.now());

        existing.setUpdatedBy(username);

        TemplateConfig updated = templateConfigRepository.update(existing);

//		try {

//			redisService.delete(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, updated.getId(), TemplateConfig.class);

//			redisService.create(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, updated, updated.getId());

//		} catch (Exception e) {

//			log.warn("Redis unavailable. Mongo updated successfully.");

//		}

        try {

            String key = updated.getId();

            redisService.delete(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, key, TemplateConfig.class);

            redisService.create(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, updated, key);

        } catch (Exception e) {

            log.warn("Redis sync failed. Mongo updated successfully.", e);

        }

        return updated;

    }

    private TemplateConfig createArchivedTemplateCorrectionIfExists(TemplateConfig updatedSpec, String username) {
        ArchivalRetrieveResponse archived = archivalRetrievalService.retrieveById(
                ReportsConstants.COLLECTION_TEMPLATE_CONFIG,
                updatedSpec.getId());

        if (archived == null || archived.getTier() == ArchivalTier.NOT_FOUND || archived.getTier() == ArchivalTier.HOT) {
            return null;
        }

        Map<String, Object> correctedFields = mapper.convertValue(updatedSpec, Map.class);
        correctedFields.entrySet().removeIf(e -> e.getValue() == null);
        correctedFields.remove(ReportsConstants.ID);
        correctedFields.remove("id");

        if (correctedFields.isEmpty()) {
            throw new IllegalArgumentException("No correction fields provided for archived template");
        }

        ArchivalCorrectionRequest request = new ArchivalCorrectionRequest();
        request.setCollectionName(ReportsConstants.COLLECTION_TEMPLATE_CONFIG);
        request.setId(updatedSpec.getId());
        request.setCorrectedFields(correctedFields);
        request.setReason(updatedSpec.getChangeReason() != null
                ? updatedSpec.getChangeReason()
                : "Archived template correction via update API");

        archivalCorrectionService.createCorrection(request, username);
        return archivalLookupService.findByIdWithFallback(
                ReportsConstants.COLLECTION_TEMPLATE_CONFIG,
                updatedSpec.getId(),
                TemplateConfig.class);
    }

    @Override

    @Transactional
    public TemplateConfig deleteById(String id) {
        String username = SecurityContextUtil.currentUserIdOrThrow();

        if (!StringUtils.hasText(id)) {

            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_ID_REQUIRED);

        }

        TemplateConfig existing = templateConfigRepository.findById(id).orElse(null);

        if (existing == null) {

            throw new DataNotFoundException(ReportsConstants.TEMPLATE_NOT_FOUND + id);

        }

        if (Boolean.TRUE.equals(existing.getIsDeleted())) {

            throw new IllegalStateException(ReportsConstants.ERR_TEMPLATE_ALREADY_ARCHIVED + id);

        }
        if (existing.isHtmlTemplate()) {
            throw new TemplateKindMismatchException(HtmlTemplateConstants.MSG_KIND_MISMATCH_DELETE);
        }
        return softDelete(existing, id, username);
    }

    /** Marks a template deleted, saves it and drops it from the cache. */
    private TemplateConfig softDelete(TemplateConfig existing, String id, String username) {

        try {

            existing.setActive(false);

            existing.setDeprecated(true);

            existing.setIsDeleted(true);

            existing.setDeletedAt(Instant.now());

            existing.setDeletedBy(username);

            TemplateConfig updated = templateConfigRepository.update(existing);

            // Sync Redis (delete from cache)

            try {

                redisService.delete(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, id, TemplateConfig.class);

            } catch (Exception e) {

                log.warn("Redis unavailable. Mongo deleted successfully.");

            }

            log.info(ReportsConstants.LOG_TEMPLATE_ARCHIVED, id);

            return updated;

        } catch (Exception ex) {

            log.error(ReportsConstants.LOG_TEMPLATE_ARCHIVE_FAILED, id, ex);

            throw new ServiceOperationException(ReportsConstants.ERR_TEMPLATE_ARCHIVE_FAILED, ex);

        }

    }

    @Override

    public byte[] generatePreview(TemplateConfig req) throws IOException {

        if (req.isHtmlTemplate()) {
            throw new TemplateKindMismatchException(HtmlTemplateConstants.MSG_KIND_MISMATCH_PREVIEW);
        }

        List<Map<String, Object>> previewData = new ArrayList<>();

        Map<String, Object> sampleRow = new LinkedHashMap<>();

        previewData.add(sampleRow);

        Iterator<Map<String, Object>> docs = previewData.iterator();

        ReportSpec spec = new ReportSpec();

        spec.setTemplateCode(req.getTemplateCode());

        spec.setReportFormat(req.getReportFormat());

        String aesKey = null;

        if (ReportFormatEnum.PDF.equals(req.getReportFormat())) {

            return pdfGenerator.generatePdfGeneric(req, docs, spec, aesKey);

        } else {

            return XLSXGenerator.generateXlsxGeneric(req, docs, spec, aesKey);

        }

    }

    @Override

    @Transactional
    public TemplateConfig rollbackTemplate(String templateId, Integer targetVersion) {
        String username = SecurityContextUtil.currentUserIdOrThrow();

        TemplateConfig current = templateConfigRepository.findById(templateId).orElse(null);

        if (current == null) {

            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_NOT_FOUND_FOR_ID + templateId);

        }
        if (current.isHtmlTemplate()) {
            throw new TemplateKindMismatchException(HtmlTemplateConstants.MSG_KIND_MISMATCH_ROLLBACK);
        }

        TemplateConfigHistory history = templateConfigHistoryRepository

                .findByTemplateIdAndVersion(templateId, targetVersion).orElse(null);

        if (history == null) {

            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_HISTORY_NOT_FOUND + targetVersion);

        }

        TemplateConfig restored;

        try {

            restored = mapper.readValue(history.getSnapshotJson(), TemplateConfig.class);

        } catch (JsonProcessingException ex) {

            throw new SystemConfigurationRollbackException(ReportsConstants.ERR_TEMPLATE_ROLLBACK_DESERIALIZE_FAILED,

                    ex);

        }

        restored.setId(current.getId());

        restored.setTemplateName(current.getTemplateName());

        restored.setProductName(current.getProductName());

        restored.setTenantId(current.getTenantId());

        restored.setOwnerType(current.getOwnerType());

        restored.setOwnerId(current.getOwnerId());

        int newVersion = current.getVersion() == null ? ReportsConstants.DEFAULT_VERSION : current.getVersion() + 1;

        restored.setVersion(newVersion);

        restored.setActive(true);

        restored.setUpdatedAt(Instant.now());

        restored.setUpdatedBy(username);

        templateConfigServiceHelperImpl.saveTemplateHistory(current,

                ReportsConstants.MSG_ROLLBACK_TO_VERSION + targetVersion);

        // UPDATE (source of truth)

        TemplateConfig updated = templateConfigRepository.update(restored);

        // SYNC REDIS (important)

        try {

            String key = updated.getId();

            redisService.delete(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, key, TemplateConfig.class);

            redisService.create(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, updated, key);

        } catch (Exception e) {

            log.warn("Redis unavailable. Mongo rollback successful.");

        }

        return updated;

    }

//	@Override

//	public List<TemplateConfig> getTemplatesByProductName(String productName) {

//

//		Criteria criteria = Criteria.where(ReportsConstants.FIELD_PRODUCT_NAME).is(productName)

//				.and(ReportsConstants.FIELD_IS_DELETED).is(false);

//		try {

//			return reportsMongoTemplateConfig.findAllWithCriteria(TemplateConfig.class, criteria);

//

//		} catch (DataAccessException ex) {

//			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_DB_ERROR, productName, ex);

//			throw ex;

//		} catch (Exception ex) {

//			log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_UNEXPECTED, productName, ex);

//			throw new ServiceOperationException(

//					ReportsConstants.FAILED_TO_FETCH_CUSTOMFIELDCONFIG_FOR_PRODUCT + productName, ex);

//		}

//

//	}

    @Override

    public List<TemplateConfig> getTemplatesByProductName(String productName) {

        try {

            List<TemplateConfig> templates =

                    templateConfigRepository.findByProductNameActiveNotDeleted(productName);

            if (templates == null || templates.isEmpty()) {

                return templates;

            }

            // The product's style template only, as before HTML templates existed (callers soft-delete what this returns).
            templates = new ArrayList<>(templates.stream().filter(t -> !t.isHtmlTemplate()).toList());
            if (templates.isEmpty()) {
                return templates;
            }

            //SORT BY VERSION DESC (LATEST FIRST)

            templates.sort((t1, t2) -> Integer.compare(

                    t2.getVersion() != null ? t2.getVersion() : 0,

                    t1.getVersion() != null ? t1.getVersion() : 0

            ));

            //RETURN ONLY LATEST TEMPLATE

            return List.of(templates.get(0));

        } catch (DataAccessException ex) {

            log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_DB_ERROR, productName, ex);

            throw ex;

        } catch (Exception ex) {

            log.error(ReportsConstants.LOG_CUSTOM_FIELD_FETCH_UNEXPECTED, productName, ex);

            throw new ServiceOperationException(

                    ReportsConstants.FAILED_TO_FETCH_CUSTOMFIELDCONFIG_FOR_PRODUCT + productName, ex);

        }

    }


    /* ========================= HTML templates (templateKind = HTML) ========================= */

    @Override
    @Transactional
    public TemplateConfig createHtml(TemplateConfig template) {
        String username = SecurityContextUtil.currentUserIdOrThrow();
        if (template == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_NULL);
        }
        if (template.getReportFormat() == null) {
            template.setReportFormat(ReportFormatEnum.PDF);
        }
        HtmlTemplateCheck check = htmlTemplates.checkForSave(template.getHtmlBody(), template.getReportFormat(),
                template.getPaperSize(), template.getOrientation());
        template.setTemplateKind(TemplateKind.HTML);
        applyHtmlCheck(template, check);
        TemplateConfig saved = persistNew(template, username);
        htmlTemplateAuditTrail.record(new HtmlTemplateAuditTrail.Change(HtmlTemplateAuditTrail.Action.CREATE,
                saved.getId(), saved.getTemplateCode(), saved.getTemplateName(), saved.getProductName(),
                saved.getVersion(), username, clock.instant(), null, fingerprint(saved)));
        return saved;
    }

    @Override
    @Transactional
    public TemplateConfig updateHtml(TemplateConfig updatedSpec) {
        String username = SecurityContextUtil.currentUserIdOrThrow();
        TemplateConfig existing = templateConfigRepository.findByIdNotDeleted(updatedSpec.getId()).orElse(null);
        if (existing == null) {
            throw new ResourceNotFoundException(ReportsConstants.ERR_TEMPLATE_NOT_FOUND_FOR_ID + updatedSpec.getId());
        }
        if (!existing.isHtmlTemplate()) {
            throw new TemplateKindMismatchException(String.format(HtmlTemplateConstants.MSG_NOT_HTML, existing.getId()));
        }
        if (updatedSpec.getProductName() != null && !updatedSpec.getProductName().equals(existing.getProductName())) {
            throw new IllegalArgumentException(ReportsConstants.PRODUCT_NAME_CANNOT_BE_MODIFIED);
        }
        ReportFormatEnum format = updatedSpec.getReportFormat() == null ? existing.getReportFormat()
                : updatedSpec.getReportFormat();
        String body = updatedSpec.getHtmlBody() == null ? existing.getHtmlBody() : updatedSpec.getHtmlBody();
        String paperSize = updatedSpec.getPaperSize() == null ? existing.getPaperSize() : updatedSpec.getPaperSize();
        String orientation = updatedSpec.getOrientation() == null ? existing.getOrientation()
                : updatedSpec.getOrientation();
        HtmlTemplateCheck check = htmlTemplates.checkForSave(body, format, paperSize, orientation);

        HtmlTemplateAuditTrail.BodyFingerprint before = fingerprint(existing);
        boolean semanticChange = !java.util.Objects.equals(existing.getHtmlBodySha256(), check.sha256())
                || !PageSetup.of(existing.getPaperSize(), existing.getOrientation()).equals(check.pageSetup());
        if (semanticChange) {
            templateConfigServiceHelperImpl.saveTemplateHistory(existing, ReportsConstants.MSG_TEMPLATE_SEMANTIC_CHANGE);
            existing.setVersion(existing.getVersion() == null ? ReportsConstants.DEFAULT_VERSION
                    : existing.getVersion() + 1);
        }
        existing.setHtmlBody(body);
        if (updatedSpec.getDescription() != null) {
            existing.setDescription(updatedSpec.getDescription());
        }
        if (updatedSpec.getRenderTimeZone() != null) {
            existing.setRenderTimeZone(updatedSpec.getRenderTimeZone());
        }
        if (updatedSpec.getLocale() != null) {
            existing.setLocale(updatedSpec.getLocale());
        }
        if (updatedSpec.getActive() != null) {
            existing.setActive(updatedSpec.getActive());
        }
        existing.setChangeReason(updatedSpec.getChangeReason());
        existing.setLastUpdateSemantic(semanticChange);
        existing.setReportFormat(format);
        applyHtmlCheck(existing, check);
        existing.setUpdatedAt(clock.instant());
        existing.setUpdatedBy(username);
        TemplateConfig updated = templateConfigRepository.update(existing);
        try {
            redisService.delete(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, updated.getId(), TemplateConfig.class);
            redisService.create(ReportsConstants.COLLECTION_TEMPLATE_CONFIG, updated, updated.getId());
        } catch (Exception e) {
            log.warn("Redis sync failed. Store updated successfully.", e);
        }
        htmlTemplateAuditTrail.record(new HtmlTemplateAuditTrail.Change(HtmlTemplateAuditTrail.Action.UPDATE,
                updated.getId(), updated.getTemplateCode(), updated.getTemplateName(), updated.getProductName(),
                updated.getVersion(), username, clock.instant(), before, fingerprint(updated)));
        return updated;
    }

    @Override
    @Transactional
    public TemplateConfig deleteHtml(String id) {
        String username = SecurityContextUtil.currentUserIdOrThrow();
        if (!StringUtils.hasText(id)) {
            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_ID_REQUIRED);
        }
        TemplateConfig existing = templateConfigRepository.findByIdNotDeleted(id).orElse(null);
        if (existing == null) {
            throw new DataNotFoundException(ReportsConstants.TEMPLATE_NOT_FOUND + id);
        }
        if (!existing.isHtmlTemplate()) {
            throw new TemplateKindMismatchException(String.format(HtmlTemplateConstants.MSG_NOT_HTML, id));
        }
        HtmlTemplateAuditTrail.BodyFingerprint before = fingerprint(existing);
        TemplateConfig deleted = softDelete(existing, id, username);
        htmlTemplateAuditTrail.record(new HtmlTemplateAuditTrail.Change(HtmlTemplateAuditTrail.Action.DELETE,
                deleted.getId(), deleted.getTemplateCode(), deleted.getTemplateName(), deleted.getProductName(),
                deleted.getVersion(), username, clock.instant(), before, null));
        return deleted;
    }

    private static void applyHtmlCheck(TemplateConfig template, HtmlTemplateCheck check) {
        template.setHtmlBodySha256(check.sha256());
        template.setHtmlBodyBytes(check.bytes());
        template.setHtmlWarnings(check.warnings().stream().map(HtmlTemplateWarning::asLine).toList());
        template.setPaperSize(check.pageSetup().paperSize());
        template.setOrientation(check.pageSetup().orientation());
    }

    /** STYLE templates never carry HTML content or its metadata, whatever the request sent. */
    private static void clearHtmlFields(TemplateConfig template) {
        template.setTemplateKind(TemplateKind.STYLE);
        template.setHtmlBody(null);
        template.setHtmlBodySha256(null);
        template.setHtmlBodyBytes(null);
        template.setHtmlWarnings(null);
    }

    private static HtmlTemplateAuditTrail.BodyFingerprint fingerprint(TemplateConfig template) {
        return new HtmlTemplateAuditTrail.BodyFingerprint(template.getHtmlBodySha256(), template.getHtmlBodyBytes());
    }

    /** A copy for list responses: HTML bodies are left out (fetch one template with /inq to get its body). */
    private TemplateConfig withoutHtmlBody(TemplateConfig template) {
        if (!template.isHtmlTemplate()) {
            return template;
        }
        TemplateConfig copy = new TemplateConfig();
        BeanUtils.copyProperties(template, copy);
        copy.setHtmlBody(null);
        return copy;
    }

}

