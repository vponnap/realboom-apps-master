package com.railcab.reports.setup.importconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import com.railcab.reports.constants.EnumHelper.CronScheduleType;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.FieldDataType;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportScope;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.setup.importconfig.dto.BulkImportResult;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationService;

class XlsxImportServicesTest {

    private final XlsxWorkbookReader reader = new XlsxWorkbookReader();

    private SystemConfigurationService systemService;
    private ReportsConfigurationService reportsService;
    private CustomFieldConfigService customFieldService;

    @BeforeEach
    void setUp() {
        systemService = mock(SystemConfigurationService.class);
        reportsService = mock(ReportsConfigurationService.class);
        customFieldService = mock(CustomFieldConfigService.class);
    }

    /** Builds a workbook where each sheet is a list of rows and the first row is the header. */
    @SafeVarargs
    private static MockMultipartFile workbook(Map.Entry<String, List<List<String>>>... sheets) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (Map.Entry<String, List<List<String>>> sheet : sheets) {
                Sheet s = wb.createSheet(sheet.getKey());
                int r = 0;
                for (List<String> values : sheet.getValue()) {
                    Row row = s.createRow(r++);
                    for (int c = 0; c < values.size(); c++) {
                        if (values.get(c) != null) {
                            row.createCell(c).setCellValue(values.get(c));
                        }
                    }
                }
            }
            wb.write(out);
            return new MockMultipartFile("file", "import.xlsx", "application/octet-stream", out.toByteArray());
        }
    }

    private static Map.Entry<String, List<List<String>>> sheet(String name, List<String>... rows) {
        return Map.entry(name, List.of(rows));
    }

    private static List<String> messages(BulkImportResult result) {
        return result.getErrors().stream().map(e -> e.getMessage()).toList();
    }

    private static List<String> row(String... values) {
        List<String> list = new ArrayList<>();
        for (String v : values) {
            list.add(v);
        }
        return list;
    }

    // ------------------------------------------------------------------ reader

    @Test
    @SuppressWarnings("unchecked")
    void theReaderTurnsSheetsIntoRowsKeyedByLowerCaseHeaders() throws Exception {
        MockMultipartFile file = workbook(sheet("Data", row("Name", " Flag ", null, "Count"), row("a", "Yes", "ignored", "5.0"),
                row(), row(null, null, null, null), row("b", "no", null, "7")));
        try (Workbook wb = reader.open(file)) {
            List<Map<String, String>> rows = reader.readSheet(wb, "Data");

            assertThat(rows).hasSize(2);
            assertThat(rows.get(0)).containsEntry("name", "a").containsEntry("flag", "Yes").containsEntry("_rownumber", "2");
            assertThat(reader.readSheet(wb, "Missing")).isEmpty();
            assertThat(reader.firstRow(wb, "Data")).isPresent();
            assertThat(reader.firstRow(wb, "Missing")).isEmpty();

            Map<String, String> first = rows.get(0);
            assertThat(reader.value(first, "NAME")).isEqualTo("a");
            assertThat(reader.value(null, "name")).isNull();
            assertThat(reader.value(first, null)).isNull();
            assertThat(reader.bool(first, "flag", false)).isTrue();
            assertThat(reader.bool(rows.get(1), "flag", true)).isFalse();
            assertThat(reader.bool(first, "absent", true)).isTrue();
            assertThat(reader.integer(first, "count")).isEqualTo(5);
            assertThat(reader.integer(first, "absent")).isNull();
            assertThat(reader.longValue(rows.get(1), "count")).isEqualTo(7L);
            assertThat(reader.longValue(first, "absent")).isNull();
        }
    }

    @Test
    void theReaderParsesDatesEnumsListsAndZones() {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("date", " 2026-03-04 ");
        row.put("blank", " ");
        row.put("fmt", "cloud");
        row.put("fmts", "csv, x-l-s-x ,, pdf");
        assertThat(reader.localDate(row, "date")).isEqualTo(LocalDate.of(2026, 3, 4));
        assertThat(reader.localDate(row, "blank")).isNull();
        assertThat(reader.localDate(row, "absent")).isNull();
        assertThat(reader.enumValue(row, "fmt", StorageCategoryEnum.class)).isEqualTo(StorageCategoryEnum.CLOUD);
        assertThat(reader.enumValue(row, "blank", StorageCategoryEnum.class)).isNull();
        assertThat(reader.enumValue("s-f-t-p".replace("-", ""), StorageCategoryEnum.class)).isEqualTo(StorageCategoryEnum.SFTP);
        assertThat(reader.enumList(Map.of("fmts", "csv, pdf"), "fmts", ReportFormatEnum.class))
                .containsExactly(ReportFormatEnum.CSV, ReportFormatEnum.PDF);
        assertThat(reader.split(null)).isEmpty();
        assertThat(reader.split("a, b ,,c")).containsExactly("a", "b", "c");
        reader.validateZone(null);
        reader.validateZone(" ");
        reader.validateZone("Asia/Kolkata");
        assertThatThrownBy(() -> reader.validateZone("Mars/Base")).isInstanceOf(java.time.DateTimeException.class);
        assertThatThrownBy(() -> reader.enumValue("nope", StorageCategoryEnum.class))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anEmptySheetHasNoRows() throws Exception {
        MockMultipartFile file = workbook(Map.entry("Empty", List.<List<String>>of()));
        try (Workbook wb = reader.open(file)) {
            assertThat(reader.readSheet(wb, "Empty")).isEmpty();
        }
    }

    // ------------------------------------------------------------------ report import

    private SystemConfiguration system() {
        SystemConfiguration s = new SystemConfiguration();
        s.setBusinessTimeZone("Asia/Kolkata");
        s.setReportScope(ReportScope.PRODUCT);
        s.setTenantId("tenant-1");
        return s;
    }

    private MockMultipartFile fullReportWorkbook() throws IOException {
        return workbook(
                sheet("ReportConfig",
                        row("productName", "reportCode", "sourceCollection", "reportFormat", "reportType", "outputFileName",
                                "fileStorageChannel", "active", "xlsxRowsPerFileLimit", "xlsxOverflowMode"),
                        row("RIDES", "RC1", "txns", "csv", "general", "daily", "sftp", "yes", "1000", "multiple-files"),
                        row("OTHER", "RC2", "txns", "pdf", null, "other", null, null, null, null),
                        row("RIDES", "RC3", "refs", "xlsx", null, "refs", null, "no", null, null)),
                sheet("ReportColumns", row("reportCode", "fieldName", "headerName", "sensitive", "sortOrder"),
                        row("RC1", "amount", "Amount", "true", "2"), row("RC1", "name", "Name", "no", "1"),
                        row("RC1", "", "ignored", null, null), row("RC1", "plain", null, null, null),
                        row("UNKNOWN", "x", "X", null, "1"), row(null, "y", "Y", null, "1")),
                sheet("ReportProcessing",
                        row("reportCode", "dateFieldName", "dateFieldType", "dateFormat", "expectedDateFormat",
                                "amountFieldName", "sortColumn", "fetchEntireCollection"),
                        row("RC1", "created", "DATE", "yyyy-MM-dd", "yyyy_mm_dd_dash", "amount", "created", "true"),
                        row("MISSING", "x", null, null, null, null, null, null)),
                sheet("ReportFilters",
                        row("reportCode", "fieldName", "value", "dataType", "condition", "operator", "dateGroup", "mandatory"),
                        row("RC1", "status", "OK", "STRING", "AND", "EQ", "no", "yes"), row("RC1", " ", "x", null, null, null, null, null)),
                sheet("ReportSchedules",
                        row("reportCode", "cronScheduleType", "reportFrequency", "dayOfWeek", "dayOfMonth", "time", "cronExpression",
                                "scheduleTimeZone", "scheduledFromDate", "scheduledToDate", "active"),
                        row("RC1", "schedule_builder", "daily", null, null, "09:30", null, null, "2026-01-01", "2026-01-31", "yes")),
                sheet("ReportDelivery", row("reportCode", "fileStorageChannel", "emailSubject", "emailRecipients", "emailCcRecipients"),
                        row("RC1", "cloud", "Subject", "a@example.com, b@example.com", null), row("RC3", null, null, null, null)),
                sheet("ReportAccess",
                        row("reportCode", "visibleToAll", "allowedDepartments", "allowedUserGroups", "allowedUsers", "allowedRoles"),
                        row("RC1", "no", "finance", "g1", "u1, u2", "ADMIN"), row("RC3", null, null, null, null, null)));
    }

    @Test
    void aWorkbookIsImportedIntoANewReportConfigurationAndProblemsAreCollected() throws Exception {
        when(systemService.fetchByProductName("RIDES")).thenReturn(system());
        when(reportsService.getConfigByProductName("RIDES")).thenReturn(null);
        when(reportsService.createOrUpdateReportConfiguration(any(), anyBoolean())).thenAnswer(i -> i.getArgument(0));
        ReportConfigurationXlsxImportService service = new ReportConfigurationXlsxImportService(reader, systemService,
                reportsService);

        BulkImportResult result = service.importWorkbook(fullReportWorkbook(), true);

        assertThat(result.getProductName()).isEqualTo("RIDES");
        assertThat(result.getReportCount()).isEqualTo(2);
        assertThat(result.isSuccess()).isFalse();
        assertThat(messages(result)).anyMatch(m -> m.contains("one productName per workbook"))
                .anyMatch(m -> m.contains("reportCode is required")).anyMatch(m -> m.contains("ReportCode not found"));
        ReportsConfiguration saved = (ReportsConfiguration) result.getReportsConfiguration();
        assertThat(saved.getActive()).isFalse();
        ReportSpec rc1 = saved.getReportSpecifications().get(0);
        assertThat(rc1.getReportCode()).isEqualTo("RC1");
        assertThat(rc1.getReportFormat()).isEqualTo(ReportFormatEnum.CSV);
        assertThat(rc1.getFileStorageChannel()).isEqualTo(StorageCategoryEnum.CLOUD);
        assertThat(rc1.getHeaderColumns()).containsExactly("name", "amount", "plain");
        assertThat(rc1.getCustomizedHeaderColumns()).containsEntry("amount", "Amount");
        assertThat(rc1.getSensitiveColumns()).containsExactly("amount");
        assertThat(rc1.getDateFieldName()).isEqualTo("created");
        assertThat(rc1.getFilters()).hasSize(1);
        assertThat(rc1.isFiltersRequired()).isTrue();
        assertThat(rc1.getCronScheduleType()).isEqualTo(CronScheduleType.SCHEDULE_BUILDER);
        assertThat(rc1.getCronExpression()).isEqualTo("0 30 09 * * ?");
        assertThat(rc1.getEmailRecipients()).containsExactly("a@example.com", "b@example.com");
        assertThat(rc1.getVisibleToAll()).isFalse();
        assertThat(rc1.getAllowedUsers()).containsExactly("u1", "u2");
        assertThat(rc1.getScheduleTimeZone()).isEqualTo("Asia/Kolkata");
        assertThat(rc1.getTenantId()).isEqualTo("tenant-1");
        assertThat(rc1.getXlsxRowsPerFileLimit()).isEqualTo(1000L);
        assertThat(saved.getReportSpecifications().get(1).getActive()).isFalse();
    }

    @Test
    void aCleanWorkbookIsReportedAsSuccessfulAndUpdatesAnExistingConfiguration() throws Exception {
        when(systemService.fetchByProductName("RIDES")).thenReturn(system());
        ReportSpec kept = new ReportSpec();
        kept.setReportCode("OLD");
        ReportSpec deleted = new ReportSpec();
        deleted.setReportCode("GONE");
        deleted.setDeleted(true);
        ReportsConfiguration existing = new ReportsConfiguration();
        existing.setId("cfg-1");
        existing.setReportSpecifications(new ArrayList<>(java.util.Arrays.asList(kept, deleted, null)));
        when(reportsService.getConfigByProductName("RIDES")).thenReturn(existing);
        when(reportsService.updateReportConfiguration(eq("cfg-1"), any())).thenAnswer(i -> i.getArgument(1));
        ReportConfigurationXlsxImportService service = new ReportConfigurationXlsxImportService(reader, systemService,
                reportsService);
        MockMultipartFile file = workbook(sheet("ReportConfig",
                row("productName", "reportCode", "sourceCollection", "reportFormat", "outputFileName"),
                row("RIDES", "RC1", "txns", "csv", "daily")));

        BulkImportResult result = service.importWorkbook(file, false);

        assertThat(result.isSuccess()).isTrue();
        ArgumentCaptor<ReportsConfiguration> sent = ArgumentCaptor.forClass(ReportsConfiguration.class);
        verify(reportsService).updateReportConfiguration(eq("cfg-1"), sent.capture());
        assertThat(sent.getValue().getReportSpecifications()).extracting(ReportSpec::getReportCode)
                .containsExactly("OLD", "RC1");
        assertThat(sent.getValue().getActive()).isTrue();
        verify(reportsService, never()).createOrUpdateReportConfiguration(any(), anyBoolean());
    }

    @Test
    void reportImportRejectsMissingSheetsAndRequiredValues() throws Exception {
        ReportConfigurationXlsxImportService service = new ReportConfigurationXlsxImportService(reader, systemService,
                reportsService);
        when(systemService.fetchByProductName("RIDES")).thenReturn(system());

        assertThatThrownBy(() -> service.importWorkbook(workbook(sheet("Other", row("a"), row("b"))), true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.importWorkbook(workbook(sheet("ReportConfig", row("productName", "reportCode"),
                row(" ", "RC1"))), true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.importWorkbook(workbook(sheet("ReportConfig", row("productName", "reportCode"),
                row("RIDES", "RC1"))), true)).hasMessageContaining("sourceCollection");
        assertThatThrownBy(() -> service.importWorkbook(workbook(sheet("ReportConfig",
                row("productName", "reportCode", "sourceCollection", "reportFormat", "outputFileName", "businessTimeZone"),
                row("RIDES", "RC1", "txns", "csv", "daily", "Mars/Base"))), true))
                .isInstanceOf(java.time.DateTimeException.class);
    }

    // ------------------------------------------------------------------ system onboarding

    private MockMultipartFile onboardingWorkbook() throws IOException {
        return workbook(
                sheet("SystemConfig", row("productName", "tenantId", "description", "businessTimeZone", "reportScope",
                        "merchantConfigEndpoint", "authToken", "active", "stepsCompleted", "aesKey"),
                        row("RIDES", "tenant-1", "Rides", "Asia/Kolkata", "both", "/merchants", "tok", "yes", "4", "key")),
                sheet("DatabaseConfig", row("databaseProvider", "databaseUri", "dremioDatabaseUri", "username", "password",
                        "source", "catalogName", "keyStorePassword", "useEncryption"),
                        row("mongo", "mongodb://x", null, "u", "p", "src", "cat", "ks", "yes")),
                sheet("StorageConfig", row("provider", "cloudVendorProvider", "region", "accessKeyId", "secretKey",
                        "bucketName", "bucketPath", "sftpHost", "sftpPort", "sftpUser", "sftpPassword", "remoteDir"),
                        row("cloud", "aws_s3", "ap-south-1", "ak", "sk", "bucket", "p/", null, null, null, null, null),
                        row("sftp", null, null, null, null, null, null, "host", "22.0", "user", "pw", "/in"),
                        row(null, null, "ignored", null, null, null, null, null, null, null, null, null)),
                sheet("ReportCapabilities", row("reportFormat", "reportType", "maxAllowedHeaderCountForPdf",
                        "maxAllowedRowCountForPdf", "maxAllowedHeaderCountForXLSX", "maxAllowedRowCountForXLSX",
                        "xlsxRowsPerFileLimit", "xlsxRowsPerSheetLimit", "xlsxOverflowMode"),
                        row("csv, pdf", "general", "10", "1000", "20", "2000", "500", "100", "multiple_files")),
                sheet("CustomFieldIndex", row("sourceCollection", "sheetName", "active"),
                        row("txns", "TxnFields", "yes"), row("", "NoCollection", null), row("refs", "RefFields", "no")),
                sheet("TxnFields", row("fieldName", "headerName", "dataType", "sensitive", "amountGroup", "dateGroup"),
                        row("amount", "Amount", "decimal", "no", "yes", "no"), row("bad", null, "string", null, null, null),
                        row("worse", "Worse", "bogus", null, null, null), row("", "skipped", "string", null, null, null)),
                sheet("RefFields", row("fieldName", "headerName", "dataType")));
    }

    @Test
    void anOnboardingWorkbookCreatesTheSystemAndCustomFieldConfigurations() throws Exception {
        when(systemService.createOrUpdateSystemConfiguration(any(), any(), any())).thenAnswer(i -> i.getArgument(0));
        when(customFieldService.getConfigIfExistsByProductName("RIDES")).thenReturn(null);
        when(customFieldService.saveCustomConfigs(any())).thenAnswer(i -> i.getArgument(0));
        SystemOnboardingXlsxImportService service = new SystemOnboardingXlsxImportService(reader, systemService,
                customFieldService);

        BulkImportResult result = service.importWorkbook(onboardingWorkbook(), null, "idx");

        ArgumentCaptor<SystemConfiguration> sent = ArgumentCaptor.forClass(SystemConfiguration.class);
        verify(systemService).createOrUpdateSystemConfiguration(sent.capture(), eq(SaveAction.AUTO_SAVE), eq("idx"));
        SystemConfiguration config = sent.getValue();
        assertThat(config.getProductName()).isEqualTo("RIDES");
        assertThat(config.getReportScope()).isEqualTo(ReportScope.BOTH);
        assertThat(config.getStepsCompleted()).isEqualTo(4);
        assertThat(config.getDatabaseProvider()).isEqualTo(DatabaseProvidersEnum.MONGO);
        assertThat(config.getDatabaseConfig().getDatabaseUri()).isEqualTo("mongodb://x");
        assertThat(config.getDatabaseConfig().getUseEncryption()).isTrue();
        assertThat(config.getFileStorageInfo()).hasSize(2);
        assertThat(config.getFileStorageInfo().get(1).getSftpPort()).isEqualTo(22);
        assertThat(config.getFileStorageInfo().get(0).getSftpPort()).isZero();
        assertThat(config.getStorageProvider()).containsExactly(StorageCategoryEnum.CLOUD, StorageCategoryEnum.SFTP);
        assertThat(config.getReportFormat()).containsExactly(ReportFormatEnum.CSV, ReportFormatEnum.PDF);
        assertThat(config.getMaxAllowedRowCountForXLSX()).isEqualTo(2000L);
        assertThat(config.getXlsxOverflowMode()).hasSize(1);

        assertThat(result.getCustomFieldCollectionCount()).isEqualTo(1);
        CustomFieldConfig custom = (CustomFieldConfig) result.getCustomFieldConfiguration();
        assertThat(custom.getCustomFieldConfigData().get(0).getFields()).hasSize(1);
        assertThat(custom.getCustomFieldConfigData().get(0).getFields().get(0).getDataType()).isEqualTo(FieldDataType.DECIMAL);
        assertThat(result.isSuccess()).isFalse();
        assertThat(messages(result)).anyMatch(m -> m.contains("sourceCollection and sheetName"))
                .anyMatch(m -> m.contains("headerName is required")).anyMatch(m -> m.contains("No valid custom fields"));
    }

    @Test
    void anExistingCustomFieldConfigurationIsUpdatedInPlace() throws Exception {
        when(systemService.createOrUpdateSystemConfiguration(any(), any(), any())).thenAnswer(i -> i.getArgument(0));
        CustomFieldConfig existing = new CustomFieldConfig();
        existing.setId("cf-1");
        when(customFieldService.getConfigIfExistsByProductName("RIDES")).thenReturn(existing);
        when(customFieldService.updateCustomConfig(any())).thenAnswer(i -> i.getArgument(0));
        SystemOnboardingXlsxImportService service = new SystemOnboardingXlsxImportService(reader, systemService,
                customFieldService);
        MockMultipartFile file = workbook(sheet("SystemConfig", row("productName"), row("RIDES")),
                sheet("CustomFieldIndex", row("sourceCollection", "sheetName"), row("txns", "TxnFields")),
                sheet("TxnFields", row("fieldName", "headerName", "dataType"), row("amount", "Amount", "string")));

        BulkImportResult result = service.importWorkbook(file, SaveAction.FINAL_SUBMIT, null);

        assertThat(result.isSuccess()).isTrue();
        assertThat(((CustomFieldConfig) result.getCustomFieldConfiguration()).getId()).isEqualTo("cf-1");
        verify(systemService).createOrUpdateSystemConfiguration(any(), eq(SaveAction.FINAL_SUBMIT), eq(null));
    }

    @Test
    void anOnboardingWorkbookWithoutCustomFieldsSavesOnlyTheSystemConfiguration() throws Exception {
        when(systemService.createOrUpdateSystemConfiguration(any(), any(), any())).thenAnswer(i -> i.getArgument(0));
        SystemOnboardingXlsxImportService service = new SystemOnboardingXlsxImportService(reader, systemService,
                customFieldService);

        BulkImportResult result = service.importWorkbook(workbook(sheet("SystemConfig", row("productName"), row("RIDES"))),
                SaveAction.AUTO_SAVE, null);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getCustomFieldConfiguration()).isNull();
        verify(customFieldService, never()).saveCustomConfigs(any());
    }

    @Test
    void onboardingRejectsAMissingSystemSheetProductNameOrTimeZone() throws Exception {
        SystemOnboardingXlsxImportService service = new SystemOnboardingXlsxImportService(reader, systemService,
                customFieldService);

        assertThatThrownBy(() -> service.importWorkbook(workbook(sheet("Other", row("a"), row("b"))), null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.importWorkbook(workbook(sheet("SystemConfig", row("productName"), row(" "))), null,
                null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.importWorkbook(workbook(sheet("SystemConfig", row("productName", "businessTimeZone"),
                row("RIDES", "Mars/Base"))), null, null)).isInstanceOf(java.time.DateTimeException.class);
    }
}
