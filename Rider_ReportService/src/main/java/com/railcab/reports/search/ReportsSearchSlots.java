package com.railcab.reports.search;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.tenant.TenantOwned;

/**
 * Turns a stored report record into what the search service indexes: the model name and a map of its generic slots
 * ({@code text1.., number1.., datetime1..}). The slot of every field is written down in Rider_SearchAPI's {@code SearchModel}, and
 * only fields a screen filters or lists by are indexed: the full record is always read from the report service's own store.
 * Secrets and personal data (keys, tokens, connection details, request and response bodies, e-mail addresses, phone numbers) are
 * never indexed. Pure and stateless.
 */
public final class ReportsSearchSlots {

    public static final String MODEL_REPORT = "REPORT";
    public static final String MODEL_REPORT_CONFIGURATION = "REPORT_CONFIGURATION";
    public static final String MODEL_REPORT_SYSTEM_CONFIG = "REPORT_SYSTEM_CONFIG";
    public static final String MODEL_REPORT_CUSTOM_FIELD = "REPORT_CUSTOM_FIELD";
    public static final String MODEL_REPORT_TEMPLATE = "REPORT_TEMPLATE";
    public static final String MODEL_REPORT_AUDIT_LOG = "REPORT_AUDIT_LOG";
    public static final String MODEL_REPORT_MERCHANT = "REPORT_MERCHANT";

    private ReportsSearchSlots() {
    }

    /** One record ready to publish: its model, its key (the record id) and its slots. */
    public record Indexable(String model, String key, Map<String, Object> slots) {
    }

    /** The search model of a record type, empty for a type that is not indexed. */
    public static Optional<String> modelOf(Object entity) {
        if (entity instanceof ReportsMetadata) {
            return Optional.of(MODEL_REPORT);
        } else if (entity instanceof ReportsConfiguration) {
            return Optional.of(MODEL_REPORT_CONFIGURATION);
        } else if (entity instanceof SystemConfiguration) {
            return Optional.of(MODEL_REPORT_SYSTEM_CONFIG);
        } else if (entity instanceof CustomFieldConfig) {
            return Optional.of(MODEL_REPORT_CUSTOM_FIELD);
        } else if (entity instanceof TemplateConfig) {
            return Optional.of(MODEL_REPORT_TEMPLATE);
        } else if (entity instanceof AuditLogEntry) {
            return Optional.of(MODEL_REPORT_AUDIT_LOG);
        } else if (entity instanceof MerchantDirectoryEntry) {
            return Optional.of(MODEL_REPORT_MERCHANT);
        }
        return Optional.empty();
    }

    /** The record as the search service indexes it; empty when the type is not indexed or the record has no id. */
    public static Optional<Indexable> of(Object entity) {
        if (entity instanceof ReportsMetadata m) {
            return indexable(MODEL_REPORT, m.getId(), m, report(m));
        } else if (entity instanceof ReportsConfiguration c) {
            return indexable(MODEL_REPORT_CONFIGURATION, c.getId(), c, configuration(c));
        } else if (entity instanceof SystemConfiguration c) {
            return indexable(MODEL_REPORT_SYSTEM_CONFIG, c.getId(), c, systemConfig(c));
        } else if (entity instanceof CustomFieldConfig c) {
            return indexable(MODEL_REPORT_CUSTOM_FIELD, c.getId(), c, customField(c));
        } else if (entity instanceof TemplateConfig t) {
            return indexable(MODEL_REPORT_TEMPLATE, t.getId(), t, template(t));
        } else if (entity instanceof AuditLogEntry a) {
            return indexable(MODEL_REPORT_AUDIT_LOG, a.getId(), a, auditLog(a));
        } else if (entity instanceof MerchantDirectoryEntry e) {
            return indexable(MODEL_REPORT_MERCHANT, e.getId(), e, merchant(e));
        }
        return Optional.empty();
    }

    private static Optional<Indexable> indexable(String model, String id, Object entity, Map<String, Object> slots) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        if (entity instanceof TenantOwned owned) {
            put(slots, "ownerKey", owned.getOwnerTenantId());
        }
        return Optional.of(new Indexable(model, id, slots));
    }

    private static Map<String, Object> report(ReportsMetadata m) {
        Map<String, Object> s = new LinkedHashMap<>();
        put(s, "text1", m.getProductName());
        put(s, "text2", m.getReportName());
        put(s, "text3", m.getFileName());
        put(s, "text4", m.getReportFormat());
        put(s, "text5", m.getFileStatus());
        put(s, "text6", m.getProcessingStatus());
        put(s, "text7", m.getDeliveryStatus());
        put(s, "text8", m.getReportFrequency());
        put(s, "text9", m.getMerchantId());
        put(s, "text10", m.getTriggeredBy());
        put(s, "text11", m.getTriggeredByUser());
        put(s, "text12", m.getFilePath());
        put(s, "text13", m.getExecutionType());
        put(s, "text14", m.getDeliveryChannel());
        put(s, "text15", m.getFileStorageChannel());
        put(s, "number1", m.getTotalRecordsProcessed());
        put(s, "number2", m.getFileSizeBytes());
        put(s, "number3", m.getTotalExecutionDurationMs());
        put(s, "number4", m.getAttemptCount());
        put(s, "datetime1", m.getExecutionStartTime());
        put(s, "datetime2", m.getExecutionEndTime());
        put(s, "datetime3", m.getQueuedAt());
        put(s, "createdAt", m.getQueuedAt() != null ? m.getQueuedAt() : m.getExecutionStartTime());
        return s;
    }

    private static Map<String, Object> configuration(ReportsConfiguration c) {
        Map<String, Object> s = new LinkedHashMap<>();
        put(s, "text1", c.getProductName());
        put(s, "text2", c.getCreatedBy());
        put(s, "text3", c.getUpdatedBy());
        put(s, "text4", c.getActive());
        put(s, "text5", c.getDeprecated());
        put(s, "text6", c.getIsDeleted());
        put(s, "text7", joined(c.getReportSpecifications(), ReportSpec::getOutputFileName));
        put(s, "text8", joined(c.getReportSpecifications(), ReportSpec::getReportFormat));
        put(s, "text9", joined(c.getReportSpecifications(), ReportSpec::getReportFrequency));
        put(s, "text10", joined(c.getReportSpecifications(), ReportsSearchSlots::scheduledTime));
        put(s, "number1", c.getVersion());
        put(s, "number2", sizeOf(c.getReportSpecifications()));
        put(s, "datetime1", c.getCreatedAt());
        put(s, "datetime2", c.getUpdatedAt());
        put(s, "createdAt", c.getCreatedAt());
        return s;
    }

    private static Map<String, Object> systemConfig(SystemConfiguration c) {
        Map<String, Object> s = new LinkedHashMap<>();
        put(s, "text1", c.getProductName());
        put(s, "text2", c.getDatabaseProvider());
        put(s, "text3", c.getDescription());
        put(s, "text4", c.getActive());
        put(s, "text5", c.getCreatedBy());
        put(s, "text6", c.getUpdatedBy());
        put(s, "text7", c.getReportScope());
        put(s, "text8", joined(c.getStorageProvider(), v -> v));
        put(s, "number1", c.getVersion());
        put(s, "datetime1", c.getCreatedAt());
        put(s, "datetime2", c.getUpdatedAt());
        put(s, "createdAt", c.getCreatedAt());
        return s;
    }

    private static Map<String, Object> customField(CustomFieldConfig c) {
        Map<String, Object> s = new LinkedHashMap<>();
        put(s, "text1", c.getProductName());
        put(s, "text2", c.getCreatedBy());
        put(s, "text3", c.getUpdatedBy());
        put(s, "text4", c.getActive());
        put(s, "text5", c.getDeprecated());
        put(s, "text6", c.getValidated());
        put(s, "text7", c.getChangeReason());
        put(s, "text8", joined(c.getCustomFieldConfigData(), CustomFieldConfigData::getSourceCollection));
        put(s, "number1", c.getVersion());
        put(s, "number2", sizeOf(c.getCustomFieldConfigData()));
        put(s, "datetime1", c.getCreatedAt());
        put(s, "datetime2", c.getUpdatedAt());
        put(s, "createdAt", c.getCreatedAt());
        return s;
    }

    private static Map<String, Object> template(TemplateConfig t) {
        Map<String, Object> s = new LinkedHashMap<>();
        put(s, "text1", t.getTemplateName());
        put(s, "text2", t.getDescription());
        put(s, "text3", t.getReportFormat());
        put(s, "text4", t.getProductName());
        put(s, "text5", t.getPaperSize());
        put(s, "text6", t.getOrientation());
        put(s, "text7", t.getFontFamily());
        put(s, "text8", t.getActive());
        put(s, "text9", t.getTemplateCode());
        put(s, "number1", t.getVersion());
        put(s, "createdAt", t.getCreatedAt());
        return s;
    }

    private static Map<String, Object> auditLog(AuditLogEntry a) {
        Map<String, Object> s = new LinkedHashMap<>();
        put(s, "text1", a.getUserId());
        put(s, "text2", a.getAction());
        put(s, "text3", a.getResource());
        put(s, "text4", a.getIp());
        put(s, "text5", a.getCollectionId());
        put(s, "text6", a.getObjectClass());
        put(s, "text7", a.getIsSuccess());
        put(s, "datetime1", a.getTimestamp());
        put(s, "datetime2", a.getLoggedDateTime());
        put(s, "createdAt", a.getTimestamp() != null ? a.getTimestamp() : a.getLoggedDateTime());
        return s;
    }

    private static Map<String, Object> merchant(MerchantDirectoryEntry e) {
        Map<String, Object> s = new LinkedHashMap<>();
        put(s, "text1", e.getProductName());
        put(s, "text2", e.getMerchantId());
        put(s, "text3", e.getMid());
        put(s, "text4", e.getMerchantName());
        put(s, "text5", e.getSubMerchantId());
        put(s, "text6", e.getMerchantVpa());
        put(s, "text7", e.getMccCode());
        put(s, "text8", e.getMerchantStatus());
        put(s, "text9", e.getStatus());
        put(s, "text10", e.getOrganizationId());
        put(s, "text11", e.getActive());
        put(s, "createdAt", e.getCreatedAt());
        return s;
    }

    /** Puts a value in its slot, as the type the search service reads it (text, number or ISO instant); null leaves the slot out. */
    private static void put(Map<String, Object> slots, String slot, Object value) {
        if (value == null) {
            return;
        }
        if (value instanceof Instant instant) {
            slots.put(slot, instant.toString());
        } else if (value instanceof Number number) {
            slots.put(slot, number);
        } else {
            slots.put(slot, String.valueOf(value));
        }
    }

    /** The distinct non-blank values of a list's items, comma separated (a list screen shows one cell for many items); null when none. */
    private static <T> String joined(List<T> items, java.util.function.Function<T, Object> value) {
        if (items == null) {
            return null;
        }
        String text = items.stream().map(value).filter(java.util.Objects::nonNull).map(String::valueOf)
                .filter(v -> !v.isBlank()).distinct().collect(java.util.stream.Collectors.joining(", "));
        return text.isEmpty() ? null : text;
    }

    /** The time of day of the first schedule of a report specification (HH:mm), if it has one. */
    private static String scheduledTime(ReportSpec spec) {
        if (spec.getSchedules() == null) {
            return null;
        }
        return spec.getSchedules().stream().map(ReportScheduleConfig::getTime).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static int sizeOf(List<?> list) {
        return list == null ? 0 : list.size();
    }
}
