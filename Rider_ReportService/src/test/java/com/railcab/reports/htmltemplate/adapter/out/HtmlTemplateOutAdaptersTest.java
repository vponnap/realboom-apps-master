package com.railcab.reports.htmltemplate.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.FieldDataType;
import com.railcab.reports.htmltemplate.adapter.out.audit.AuditLogHtmlTemplateAuditTrail;
import com.railcab.reports.htmltemplate.adapter.out.customfield.CustomFieldConfigCatalog;
import com.railcab.reports.htmltemplate.domain.CustomFieldCatalog.CustomField;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateAuditTrail;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.service.AuditLogService;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.FieldMeta;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;

/** The audit-trail and custom-field adapters. */
class HtmlTemplateOutAdaptersTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void auditEntryHoldsWhoWhenWhichAndTheBodyHashButNeverTheBody() throws Exception {
        AuditLogService auditLogService = mock(AuditLogService.class);
        AuditLogHtmlTemplateAuditTrail trail = new AuditLogHtmlTemplateAuditTrail(auditLogService, objectMapper);
        Instant at = Instant.parse("2026-10-25T10:15:30Z");

        trail.record(new HtmlTemplateAuditTrail.Change(HtmlTemplateAuditTrail.Action.UPDATE, "t-1", "RIDES_SUMMARY_AB12",
                "Summary", "RIDES", 3, "admin-7", at, new HtmlTemplateAuditTrail.BodyFingerprint("aaa", 10),
                new HtmlTemplateAuditTrail.BodyFingerprint("bbb", 12)));

        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditLogService).log(captor.capture());
        AuditLogEntry entry = captor.getValue();
        assertThat(entry.getAction()).isEqualTo("HTML_TEMPLATE_UPDATE");
        assertThat(entry.getUserId()).isEqualTo("admin-7");
        assertThat(entry.getTimestamp()).isEqualTo(at);
        assertThat(entry.getResource()).isEqualTo("/api/v1/reports/template-config/html/t-1");
        assertThat(entry.getObjectClass()).isEqualTo("report-template");
        assertThat(entry.getIsSuccess()).isTrue();
        assertThat(entry.getResponseBody()).isNull();
        JsonNode payload = objectMapper.readTree(
                new String(Base64.getDecoder().decode(entry.getRequestBody()), StandardCharsets.UTF_8));
        assertThat(payload.get("templateCode").asText()).isEqualTo("RIDES_SUMMARY_AB12");
        assertThat(payload.get("version").asInt()).isEqualTo(3);
        assertThat(payload.get("before").get("sha256").asText()).isEqualTo("aaa");
        assertThat(payload.get("after").get("bytes").asInt()).isEqualTo(12);
        assertThat(payload.has("htmlBody")).isFalse();
    }

    @Test
    void auditOfCreateAndDeleteHasOnlyOneSideAndFailuresAreSwallowed() throws Exception {
        AuditLogService auditLogService = mock(AuditLogService.class);
        AuditLogHtmlTemplateAuditTrail trail = new AuditLogHtmlTemplateAuditTrail(auditLogService, objectMapper);
        trail.record(new HtmlTemplateAuditTrail.Change(HtmlTemplateAuditTrail.Action.CREATE, "t", "c", "n", "p", 1, "u",
                Instant.EPOCH, null, new HtmlTemplateAuditTrail.BodyFingerprint("h", 1)));
        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditLogService).log(captor.capture());
        JsonNode payload = objectMapper.readTree(Base64.getDecoder().decode(captor.getValue().getRequestBody()));
        assertThat(payload.get("before").isNull()).isTrue();

        doThrow(new IllegalStateException("store down")).when(auditLogService).log(any());
        assertThatCode(() -> trail.record(new HtmlTemplateAuditTrail.Change(HtmlTemplateAuditTrail.Action.DELETE, "t",
                "c", "n", "p", 1, "u", Instant.EPOCH, null, null))).doesNotThrowAnyException();
        assertThatCode(() -> trail.record(null)).doesNotThrowAnyException();
    }

    @Test
    void customFieldsComeFromTheActiveConfigurationInOrder() {
        CustomFieldConfigRepository repository = mock(CustomFieldConfigRepository.class);
        CustomFieldConfig config = new CustomFieldConfig();
        CustomFieldConfigData active = new CustomFieldConfigData();
        active.setFields(List.of(new FieldMeta("driverRating", "Driver rating", FieldDataType.DECIMAL, false, false, false),
                new FieldMeta("aadhaar", null, null, true, false, false), new FieldMeta(" ", "blank", null, false, false, false)));
        CustomFieldConfigData inactive = new CustomFieldConfigData();
        inactive.setActive(false);
        inactive.setFields(List.of(new FieldMeta("old", "Old", null, false, false, false)));
        config.setCustomFieldConfigData(java.util.Arrays.asList(active, inactive, null));
        when(repository.findByProductNameActiveLatest("RIDES")).thenReturn(Optional.of(config));
        when(repository.findByProductNameActiveLatest("NONE")).thenReturn(Optional.empty());

        CustomFieldConfigCatalog catalog = new CustomFieldConfigCatalog(repository);

        assertThat(catalog.fieldsOf("RIDES")).containsExactly(
                new CustomField("driverRating", "Driver rating", "DECIMAL", false),
                new CustomField("aadhaar", "aadhaar", "", true));
        assertThat(catalog.fieldsOf("NONE")).isEmpty();
        assertThat(catalog.fieldsOf(" ")).isEmpty();
    }
}
