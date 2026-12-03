package com.railcab.reports.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

/** What the search service is given for each kind of report record: its model, key and slots, and nothing sensitive. */
class ReportsSearchSlotsTest {

    private static final Instant QUEUED = Instant.parse("2026-10-24T05:00:00Z");

    private static ReportsSearchSlots.Indexable indexed(Object entity) {
        return ReportsSearchSlots.of(entity).orElseThrow();
    }

    @Test
    void aGeneratedReportIsIndexedUnderItsOrganizationWithTheFieldsAScreenFiltersBy() {
        ReportsMetadata report = new ReportsMetadata();
        report.setId("r1");
        report.setOwnerTenantId("org-1");
        report.setProductName("Matrimony");
        report.setReportName("Daily signups");
        report.setReportFormat(ReportFormatEnum.CSV);
        report.setFileStatus(FileStatusEnum.FAILED);
        report.setTotalRecordsProcessed(120L);
        report.setQueuedAt(QUEUED);

        ReportsSearchSlots.Indexable result = indexed(report);

        assertThat(result.model()).isEqualTo(ReportsSearchSlots.MODEL_REPORT);
        assertThat(result.key()).isEqualTo("r1");
        Map<String, Object> slots = result.slots();
        assertThat(slots).containsEntry("ownerKey", "org-1").containsEntry("text1", "Matrimony").containsEntry("text2", "Daily signups")
                .containsEntry("text4", "CSV").containsEntry("text5", "FAILED").containsEntry("number1", 120L)
                .containsEntry("datetime3", "2026-10-24T05:00:00Z").containsEntry("createdAt", "2026-10-24T05:00:00Z");
    }

    @Test
    void fieldsThatAreNotSetLeaveTheirSlotOutInsteadOfIndexingTheWordNull() {
        ReportsMetadata report = new ReportsMetadata();
        report.setId("r1");

        assertThat(indexed(report).slots()).doesNotContainKeys("text1", "number1", "datetime1", "ownerKey").doesNotContainValue("null");
    }

    @Test
    void aRecordWithoutAnIdOrOfAnUnknownTypeIsNotIndexed() {
        assertThat(ReportsSearchSlots.of(new ReportsMetadata())).isEmpty();
        assertThat(ReportsSearchSlots.of("not a report record")).isEmpty();
        assertThat(ReportsSearchSlots.of(null)).isEmpty();
        assertThat(ReportsSearchSlots.modelOf("not a report record")).isEmpty();
    }

    @Test
    void everyRecordTypeHasItsOwnModel() {
        assertThat(ReportsSearchSlots.modelOf(new ReportsMetadata())).contains("REPORT");
        assertThat(ReportsSearchSlots.modelOf(new ReportsConfiguration())).contains("REPORT_CONFIGURATION");
        assertThat(ReportsSearchSlots.modelOf(new SystemConfiguration())).contains("REPORT_SYSTEM_CONFIG");
        assertThat(ReportsSearchSlots.modelOf(new CustomFieldConfig())).contains("REPORT_CUSTOM_FIELD");
        assertThat(ReportsSearchSlots.modelOf(new TemplateConfig())).contains("REPORT_TEMPLATE");
        assertThat(ReportsSearchSlots.modelOf(new AuditLogEntry())).contains("REPORT_AUDIT_LOG");
        assertThat(ReportsSearchSlots.modelOf(new MerchantDirectoryEntry())).contains("REPORT_MERCHANT");
    }

    @Test
    void aConfigurationCountsItsSpecificationsAndKeepsItsVersion() {
        ReportsConfiguration configuration = new ReportsConfiguration();
        configuration.setId("c1");
        configuration.setProductName("Matrimony");
        configuration.setVersion(3);
        configuration.setActive(true);
        configuration.setReportSpecifications(List.of(new com.railcab.reports.setup.reportsconfig.model.ReportSpec(),
                new com.railcab.reports.setup.reportsconfig.model.ReportSpec()));

        ReportsSearchSlots.Indexable result = indexed(configuration);

        assertThat(result.model()).isEqualTo("REPORT_CONFIGURATION");
        assertThat(result.slots()).containsEntry("text1", "Matrimony").containsEntry("text4", "true")
                .containsEntry("number1", 3).containsEntry("number2", 2);
    }

    @Test
    void theSystemConfigurationNeverCarriesItsKeysTokensOrConnectionDetails() {
        SystemConfiguration config = new SystemConfiguration();
        config.setId("s1");
        config.setProductName("Matrimony");
        config.setAesKey("SECRET-AES-KEY");
        config.setAuthToken("SECRET-AUTH-TOKEN");
        config.setEtlCallbackToken("SECRET-CALLBACK");
        config.setMerchantConfigEndpoint("https://internal.example/merchants");

        Map<String, Object> slots = indexed(config).slots();

        assertThat(slots.values().toString()).doesNotContain("SECRET").doesNotContain("internal.example");
        assertThat(slots).containsEntry("text1", "Matrimony");
    }

    @Test
    void theAuditLogKeepsWhoDidWhatButNeverTheRequestOrResponseBodies() {
        AuditLogEntry entry = new AuditLogEntry();
        entry.setId("a1");
        entry.setUserId("u1");
        entry.setAction("DOWNLOAD");
        entry.setRequestBody("{\"password\":\"hunter2\"}");
        entry.setResponseBody("{\"token\":\"abc\"}");
        entry.setTimestamp(QUEUED);

        Map<String, Object> slots = indexed(entry).slots();

        assertThat(slots).containsEntry("text1", "u1").containsEntry("text2", "DOWNLOAD").containsEntry("datetime1", "2026-10-24T05:00:00Z");
        assertThat(slots.values().toString()).doesNotContain("hunter2").doesNotContain("abc");
    }

    @Test
    void aMerchantNeverCarriesItsEmailOrMobileNumber() {
        MerchantDirectoryEntry merchant = new MerchantDirectoryEntry();
        merchant.setId("m1");
        merchant.setMerchantName("Asha Stores");
        merchant.setEmail("asha@example.com");
        merchant.setMobileNumber("+919876543210");

        Map<String, Object> slots = indexed(merchant).slots();

        assertThat(slots).containsEntry("text4", "Asha Stores");
        assertThat(slots.values().toString()).doesNotContain("asha@example.com").doesNotContain("9876543210");
    }

    @Test
    void aTemplateIsIndexedByNameFormatAndPage() {
        TemplateConfig template = new TemplateConfig();
        template.setId("t1");
        template.setTemplateName("Monthly PDF");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setPaperSize("A4");

        assertThat(indexed(template).slots()).containsEntry("text1", "Monthly PDF").containsEntry("text3", "PDF").containsEntry("text5", "A4");
    }

    @Test
    void aCustomFieldConfigurationCountsItsFields() {
        CustomFieldConfig config = new CustomFieldConfig();
        config.setId("f1");
        config.setProductName("Matrimony");
        config.setCustomFieldConfigData(List.of());

        assertThat(indexed(config).slots()).containsEntry("text1", "Matrimony").containsEntry("number2", 0);
    }

    @Test
    void aConfigurationListsTheFileNamesFormatsFrequenciesAndTimesOfItsSpecificationsInOneCellEach() {
        com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig schedule = new com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig();
        schedule.setTime("06:30");
        com.railcab.reports.setup.reportsconfig.model.ReportSpec first = new com.railcab.reports.setup.reportsconfig.model.ReportSpec();
        first.setOutputFileName("daily");
        first.setReportFormat(ReportFormatEnum.CSV);
        first.setReportFrequency(com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum.DAILY);
        first.setSchedules(List.of(schedule));
        com.railcab.reports.setup.reportsconfig.model.ReportSpec second = new com.railcab.reports.setup.reportsconfig.model.ReportSpec();
        second.setOutputFileName("daily");
        second.setReportFormat(ReportFormatEnum.PDF);
        ReportsConfiguration configuration = new ReportsConfiguration();
        configuration.setId("c1");
        configuration.setReportSpecifications(List.of(first, second));

        Map<String, Object> slots = indexed(configuration).slots();

        assertThat(slots).containsEntry("text7", "daily").containsEntry("text8", "CSV, PDF").containsEntry("text9", "DAILY")
                .containsEntry("text10", "06:30");
    }

    @Test
    void theStorageProvidersOfASystemConfigurationAndTheSourceCollectionsOfCustomFieldsAreListedInOneCell() {
        SystemConfiguration system = new SystemConfiguration();
        system.setId("s1");
        system.setStorageProvider(List.of(com.railcab.reports.constants.EnumHelper.StorageCategoryEnum.CLOUD,
                com.railcab.reports.constants.EnumHelper.StorageCategoryEnum.SFTP));
        com.railcab.reports.setup.customfield.dto.CustomFieldConfigData a = new com.railcab.reports.setup.customfield.dto.CustomFieldConfigData();
        a.setSourceCollection("orders");
        com.railcab.reports.setup.customfield.dto.CustomFieldConfigData b = new com.railcab.reports.setup.customfield.dto.CustomFieldConfigData();
        b.setSourceCollection("orders");
        CustomFieldConfig custom = new CustomFieldConfig();
        custom.setId("f1");
        custom.setCustomFieldConfigData(List.of(a, b));

        assertThat(indexed(system).slots()).containsEntry("text8", "CLOUD, SFTP");
        assertThat(indexed(custom).slots()).containsEntry("text8", "orders");
    }

    @Test
    void aGeneratedReportCarriesItsStorageChannelAndATemplateItsVersionAndActiveFlag() {
        ReportsMetadata report = new ReportsMetadata();
        report.setId("r1");
        report.setFileStorageChannel(com.railcab.reports.constants.EnumHelper.StorageCategoryEnum.MOUNT);
        report.setFilePath("out/2026/daily.csv");
        TemplateConfig template = new TemplateConfig();
        template.setId("t1");
        template.setVersion(2);
        template.setActive(true);
        template.setTemplateCode("MONTHLY");

        assertThat(indexed(report).slots()).containsEntry("text15", "MOUNT").containsEntry("text12", "out/2026/daily.csv");
        assertThat(indexed(template).slots()).containsEntry("text8", "true").containsEntry("text9", "MONTHLY").containsEntry("number1", 2);
    }
}
