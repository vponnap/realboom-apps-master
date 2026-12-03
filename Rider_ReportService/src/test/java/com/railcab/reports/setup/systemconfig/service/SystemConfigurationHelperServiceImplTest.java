package com.railcab.reports.setup.systemconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.CloudVendorEnum;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.FieldDataType;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.exception.UnsupportedProviderException;
import com.railcab.reports.datasources.factory.DataSourceFactory;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.exceptions.ValidationException;
import com.railcab.reports.generation.storage.exception.StorageValidationException;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.railcab.reports.notification.exception.MailValidationException;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.setup.customfield.dto.ExcelParseResult;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.model.TempStorage;
import com.railcab.reports.setup.systemconfig.repository.TempStorageRepository;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.util.security.AESUtil;
import com.sun.net.httpserver.HttpServer;

@ExtendWith(MockitoExtension.class)
class SystemConfigurationHelperServiceImplTest {

    private static final String INDEX = "idx-1";

    @Mock
    private AESUtil aesUtil;
    @Mock
    private TempStorageRepository tempStorageRepository;
    @Mock
    private TemplateConfigRepository templateConfigRepository;
    @Mock
    private DataSourceFactory dataSourceFactory;
    @Mock
    private FileUploadMetadataRepository fileUploadMetadataRepository;

    private SystemConfigurationHelperServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SystemConfigurationHelperServiceImpl(new ObjectMapper(), aesUtil, tempStorageRepository,
                templateConfigRepository, dataSourceFactory, fileUploadMetadataRepository);
    }

    private void keyAvailable() {
        TempStorage temp = new TempStorage();
        temp.setKvObj(Map.of(com.railcab.reports.constants.ReportsConstants.FIELD_AES_KEY, "the-key"));
        when(tempStorageRepository.findById(INDEX)).thenReturn(Optional.of(temp));
    }

    private static SystemConfiguration configWithSecrets() {
        SystemConfiguration config = new SystemConfiguration();
        config.setProductName("RIDES");
        FileStorageInfo storage = new FileStorageInfo();
        storage.setAccessKeyId("ak");
        storage.setSecretKey("sk");
        storage.setSftpPassword("pw");
        config.setFileStorageInfo(new ArrayList<>(List.of(storage)));
        DatabaseConfig db = new DatabaseConfig();
        db.setDatabaseUri("mongodb://x");
        db.setKeyStorePassword("ks");
        config.setDatabaseConfig(db);
        config.setAesKey("root");
        return config;
    }

    @Test
    void fetchAesKeyFailsWhenTheTempRecordIsGoneOrHasNoKey() {
        when(tempStorageRepository.findById("gone")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.fetchAesKeyFromTempStorage("gone")).isInstanceOf(IllegalStateException.class);

        TempStorage noKey = new TempStorage();
        when(tempStorageRepository.findById("nokey")).thenReturn(Optional.of(noKey));
        assertThatThrownBy(() -> service.fetchAesKeyFromTempStorage("nokey")).isInstanceOf(IllegalStateException.class);

        TempStorage other = new TempStorage();
        other.setKvObj(Map.of("other", "x"));
        when(tempStorageRepository.findById("other")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.fetchAesKeyFromTempStorage("other")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void encryptSensitiveFieldsEncryptsEverySecretWithTheTempKey() throws Exception {
        keyAvailable();
        when(aesUtil.encryptdataReq(anyString(), eq("the-key"))).thenAnswer(i -> "enc(" + i.getArgument(0) + ")");
        SystemConfiguration config = configWithSecrets();

        SystemConfiguration result = service.encryptSensitiveFields(config, INDEX);

        FileStorageInfo storage = result.getFileStorageInfo().get(0);
        assertThat(storage.getAccessKeyId()).isEqualTo("enc(ak)");
        assertThat(storage.getSecretKey()).isEqualTo("enc(sk)");
        assertThat(storage.getSftpPassword()).isEqualTo("enc(pw)");
        assertThat(result.getDatabaseConfig().getDatabaseUri()).isEqualTo("enc(mongodb://x)");
        assertThat(result.getDatabaseConfig().getKeyStorePassword()).isEqualTo("enc(ks)");
        assertThat(result.getAesKey()).isEqualTo("enc(root)");
    }

    @Test
    void encryptSensitiveFieldsSkipsMissingSections() throws Exception {
        keyAvailable();
        SystemConfiguration config = new SystemConfiguration();
        assertThat(service.encryptSensitiveFields(config, INDEX)).isSameAs(config);
        verify(aesUtil, never()).encryptdataReq(any(), any());
    }

    @Test
    void decryptSensitiveFieldsDecryptsAndKeepsValuesThatAreNotEncrypted() throws Exception {
        keyAvailable();
        when(aesUtil.decryptdataReq(anyString(), eq("the-key"))).thenAnswer(i -> {
            String v = i.getArgument(0);
            if (v.equals("plain-secret")) {
                throw new IllegalArgumentException("not encrypted");
            }
            return "dec(" + v + ")";
        });
        SystemConfiguration config = configWithSecrets();
        config.getFileStorageInfo().get(0).setSecretKey("plain-secret");

        SystemConfiguration result = service.decryptSensitiveFields(config, INDEX);

        FileStorageInfo storage = result.getFileStorageInfo().get(0);
        assertThat(storage.getAccessKeyId()).isEqualTo("dec(ak)");
        assertThat(storage.getSecretKey()).isEqualTo("plain-secret");
        assertThat(storage.getSftpPassword()).isEqualTo("dec(pw)");
        assertThat(result.getDatabaseConfig().getDatabaseUri()).isEqualTo("dec(mongodb://x)");
        assertThat(result.getDatabaseConfig().getKeyStorePassword()).isEqualTo("dec(ks)");
        assertThat(result.getAesKey()).isEqualTo("dec(root)");
    }

    @Test
    void decryptSensitiveFieldsIgnoresBlankValuesAndMissingSections() throws Exception {
        keyAvailable();
        SystemConfiguration config = new SystemConfiguration();
        FileStorageInfo storage = new FileStorageInfo();
        storage.setAccessKeyId(" ");
        config.setFileStorageInfo(List.of(storage));
        DatabaseConfig db = new DatabaseConfig();
        db.setDatabaseUri("");
        config.setDatabaseConfig(db);
        config.setAesKey(" ");

        assertThat(service.decryptSensitiveFields(config, INDEX)).isSameAs(config);
        verify(aesUtil, never()).decryptdataReq(any(), any());
    }

    @Test
    void decryptSensitiveFieldsRethrowsWhenTheKeyIsUnavailable() {
        when(tempStorageRepository.findById(INDEX)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.decryptSensitiveFields(new SystemConfiguration(), INDEX))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void mergeMissingFieldsFillsOnlyWhatTheIncomingConfigLeavesOut() {
        SystemConfiguration existing = configWithSecrets();
        existing.setReportFormat(List.of(ReportFormatEnum.CSV));
        existing.setReportType(List.of(com.railcab.reports.constants.EnumHelper.ReportTypeEnum.GENERAL));
        existing.setStorageProvider(List.of(com.railcab.reports.constants.EnumHelper.StorageCategoryEnum.SFTP));
        existing.setDescription("desc");
        existing.setBusinessTimeZone("Asia/Kolkata");
        existing.setEtlIntegrationEnabled(true);
        existing.setEtlTriggerMode(com.railcab.reports.constants.EnumHelper.EtlTriggerMode.CALLBACK);
        existing.setEtlCallbackToken("tok");
        SystemConfiguration incoming = new SystemConfiguration();
        incoming.setEtlIntegrationEnabled(null);

        service.mergeMissingFields(existing, incoming);

        assertThat(incoming.getReportFormat()).containsExactly(ReportFormatEnum.CSV);
        assertThat(incoming.getReportType()).isNotEmpty();
        assertThat(incoming.getDatabaseConfig()).isSameAs(existing.getDatabaseConfig());
        assertThat(incoming.getFileStorageInfo()).isSameAs(existing.getFileStorageInfo());
        assertThat(incoming.getStorageProvider()).isEqualTo(existing.getStorageProvider());
        assertThat(incoming.getAesKey()).isEqualTo("root");
        assertThat(incoming.getDescription()).isEqualTo("desc");
        assertThat(incoming.getBusinessTimeZone()).isEqualTo("Asia/Kolkata");
        assertThat(incoming.getEtlIntegrationEnabled()).isTrue();
        assertThat(incoming.getEtlTriggerMode()).isNotNull();
        assertThat(incoming.getEtlCallbackToken()).isEqualTo("tok");

        SystemConfiguration keeps = new SystemConfiguration();
        keeps.setDescription("mine");
        keeps.setAesKey("k");
        keeps.setReportFormat(List.of(ReportFormatEnum.PDF));
        service.mergeMissingFields(existing, keeps);
        assertThat(keeps.getDescription()).isEqualTo("mine");
        assertThat(keeps.getAesKey()).isEqualTo("k");
        assertThat(keeps.getReportFormat()).containsExactly(ReportFormatEnum.PDF);

        service.mergeMissingFields(null, keeps);
        service.mergeMissingFields(existing, null);
    }

    @Test
    void hasMeaningfulChangesIgnoresNonVersionedFieldsOnly() {
        SystemConfiguration a = new SystemConfiguration();
        a.setProductName("P");
        a.setDescription("one");
        a.setVersion(1);
        SystemConfiguration b = new SystemConfiguration();
        b.setProductName("P");
        b.setDescription("two");
        b.setVersion(2);
        assertThat(service.hasMeaningfulChanges(a, b)).isFalse();

        b.setProductName("Q");
        assertThat(service.hasMeaningfulChanges(a, b)).isTrue();

        SystemConfiguration longValue = new SystemConfiguration();
        longValue.setProductName("P");
        longValue.setBusinessTimeZone("x".repeat(300));
        assertThat(service.hasMeaningfulChanges(a, longValue)).isTrue();
        assertThat(service.hasMeaningfulChanges(null, a)).isTrue();
    }

    @Test
    void validateSftpRejectsMissingAndIncompleteSettings() {
        assertThatThrownBy(() -> service.validateSftp(null)).isInstanceOf(IllegalArgumentException.class);
        FileStorageInfo info = new FileStorageInfo();
        info.setSftpHost("h");
        assertThatThrownBy(() -> service.validateSftp(info)).isInstanceOf(StorageValidationException.class);
    }

    @Test
    void validateSftpReportsConnectionFailure() {
        FileStorageInfo info = new FileStorageInfo();
        info.setSftpHost("127.0.0.1");
        info.setSftpPort(1);
        info.setSftpUser("u");
        info.setSftpPassword("p");
        info.setRemoteDir("/in");
        assertThatThrownBy(() -> service.validateSftp(info)).isInstanceOf(StorageValidationException.class);
    }

    @Test
    void validateCloudChecksTheProviderBeforeCallingOut() {
        assertThatThrownBy(() -> service.validateCloud(null)).isInstanceOf(IllegalArgumentException.class);
        FileStorageInfo noProvider = new FileStorageInfo();
        assertThatThrownBy(() -> service.validateCloud(noProvider)).isInstanceOf(StorageValidationException.class);
        FileStorageInfo azure = new FileStorageInfo();
        azure.setCloudVendorProvider(CloudVendorEnum.AZURE_BLOB);
        assertThatThrownBy(() -> service.validateCloud(azure)).isInstanceOf(UnsupportedProviderException.class);
        FileStorageInfo s3Incomplete = new FileStorageInfo();
        s3Incomplete.setCloudVendorProvider(CloudVendorEnum.AWS_S3);
        s3Incomplete.setBucketName("b");
        assertThatThrownBy(() -> service.validateCloud(s3Incomplete)).isInstanceOf(StorageValidationException.class);
    }

    @Test
    void validateCloudWrapsAnUnreachableOrRejectedBucketAsAValidationFailure() {
        FileStorageInfo s3 = new FileStorageInfo();
        s3.setCloudVendorProvider(CloudVendorEnum.AWS_S3);
        s3.setBucketName("no-such-bucket-for-tests");
        s3.setRegion("not-a-real-region-1");
        s3.setAccessKeyId("AKIAEXAMPLE");
        s3.setSecretKey("secret");
        assertThatThrownBy(() -> service.validateCloud(s3)).isInstanceOf(StorageValidationException.class);
    }

    @Test
    void validateSmtpRejectsMissingConfigAndUnreachableServer() {
        assertThatThrownBy(() -> service.validateSmtp(null)).isInstanceOf(IllegalArgumentException.class);
        MailConfig incomplete = new MailConfig();
        incomplete.setHost("h");
        assertThatThrownBy(() -> service.validateSmtp(incomplete)).isInstanceOf(MailValidationException.class);

        MailConfig unreachable = new MailConfig();
        unreachable.setHost("127.0.0.1");
        unreachable.setPort(1);
        unreachable.setUsername("user@example.com");
        unreachable.setPassword("pw");
        unreachable.setFromEmail("from@example.com");
        assertThatThrownBy(() -> service.validateSmtp(unreachable)).isInstanceOf(MailValidationException.class);
    }

    @Test
    void validateMailgunHandlesMissingConfigStatusCodesAndConnectionErrors() throws IOException {
        assertThat(service.validateMailgun(null).isSuccess()).isFalse();
        MailConfig incomplete = new MailConfig();
        assertThat(service.validateMailgun(incomplete).getStatusCode()).isEqualTo(400);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/denied", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            MailConfig ok = new MailConfig();
            ok.setUrl(base + "/ok");
            ok.setFromEmail("from@example.com");
            ok.setPassword("key");
            CommonResponseObject success = service.validateMailgun(ok);
            assertThat(success.isSuccess()).isTrue();
            assertThat(success.getStatusCode()).isEqualTo(200);
            assertThat((Map<String, Object>) success.getResponseObject()).containsEntry(com.railcab.reports.constants.ReportsConstants.RESPONSE_CONNECTION_ACTIVE, true);

            MailConfig denied = new MailConfig();
            denied.setUrl(base + "/denied");
            denied.setFromEmail("from@example.com");
            denied.setPassword("key");
            CommonResponseObject failure = service.validateMailgun(denied);
            assertThat(failure.isSuccess()).isFalse();
            assertThat(failure.getStatusCode()).isEqualTo(422);
        } finally {
            server.stop(0);
        }

        MailConfig down = new MailConfig();
        down.setUrl("http://127.0.0.1:1/x");
        down.setFromEmail("from@example.com");
        down.setPassword("key");
        assertThat(service.validateMailgun(down).getStatusCode()).isEqualTo(422);
    }

    private static MockMultipartFile workbook(Object[][]... sheets) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            int n = 0;
            for (Object[][] rows : sheets) {
                Sheet sheet = wb.createSheet(((String) rows[0][0]));
                for (int r = 1; r < rows.length; r++) {
                    Row row = sheet.createRow(r - 1);
                    for (int c = 0; c < rows[r].length; c++) {
                        if (rows[r][c] != null) {
                            row.createCell(c).setCellValue(String.valueOf(rows[r][c]));
                        }
                    }
                }
                n++;
            }
            wb.write(out);
            return new MockMultipartFile("file", "fields.xlsx", "application/octet-stream", out.toByteArray());
        }
    }

    private DatabaseConfig dbWithFields(String collection, List<String> fields) {
        DatabaseConfig db = new DatabaseConfig();
        db.setDatabaseProvider(DatabaseProvidersEnum.MONGO);
        UnifiedDataSourceClient client = mock(UnifiedDataSourceClient.class);
        MongoDataResponse response = new MongoDataResponse();
        response.setFields(fields);
        CommonResponseObject wrapper = CommonResponseObject.buildResponse(true, "ok", response, 200, null);
        when(dataSourceFactory.resolve(DatabaseProvidersEnum.MONGO)).thenReturn(client);
        when(client.fetchFieldsData(eq(db), eq(OperationsEnum.FIELDS), eq(collection))).thenReturn(wrapper);
        return db;
    }

    @Test
    void parseExcelCollectsValidFieldsAndReportsEveryKindOfRowProblem() throws Exception {
        DatabaseConfig db = dbWithFields("txns", List.of("amount", "currency", "status", "created", "extra"));
        Object[][] sheet = {
                {"txns"},
                {"header", "ignored"},
                {"amount", "Amount", "decimal", "yes", "true", "n"},
                {"currency", "Currency", "string"},
                {"unknown", "Unknown", "string"},
                {"status", null, "string"},
                {"created", "Amount", "string"},
                {"extra", "Extra", null},
                {"currency", "Cur2", "notatype"},
                {null, "blank row"},
        };
        Object[][] unknownSheet = {{"other"}, {"h"}, {"a", "b", "string"}};
        MockMultipartFile file = workbook(sheet, unknownSheet);

        ExcelParseResult result = service.parseExcel(file, "RIDES", 1, db, List.of("TXNS", "other-coll"));

        assertThat(result.getSuccessConfigs()).hasSize(1);
        assertThat(result.getSuccessConfigs().get(0).getSourceCollection()).isEqualTo("txns");
        assertThat(result.getSuccessConfigs().get(0).getFields()).extracting("fieldName")
                .containsExactly("amount", "currency");
        assertThat(result.getSuccessConfigs().get(0).getFields().get(0).getSensitive()).isTrue();
        assertThat(result.getSuccessConfigs().get(0).getFields().get(0).getAmountGroup()).isTrue();
        assertThat(result.getSuccessConfigs().get(0).getFields().get(0).getDateGroup()).isFalse();
        assertThat(result.getSuccessConfigs().get(0).getFields().get(0).getDataType()).isEqualTo(FieldDataType.DECIMAL);
        assertThat(result.getFailures()).extracting("reason").hasSize(6);
        assertThat(result.getFailures()).extracting("collection").contains("other");
    }

    @Test
    void parseExcelFailsForAnInvalidCollectionsObjectAndEmptyFieldLists() throws Exception {
        MockMultipartFile file = workbook(new Object[][] {{"txns"}, {"h"}, {"a", "b", "string"}});
        assertThatThrownBy(() -> service.parseExcel(file, "P", 1, new DatabaseConfig(), "not-a-collection"))
                .isInstanceOf(ServiceOperationException.class);

        DatabaseConfig db = dbWithFields("txns", List.of());
        assertThatThrownBy(() -> service.parseExcel(file, "P", 1, db, List.of("txns")))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void parseExcelFailsWhenTheFieldsResponseIsNotAMongoResponse() throws Exception {
        DatabaseConfig db = new DatabaseConfig();
        db.setDatabaseProvider(DatabaseProvidersEnum.MONGO);
        UnifiedDataSourceClient client = mock(UnifiedDataSourceClient.class);
        when(dataSourceFactory.resolve(DatabaseProvidersEnum.MONGO)).thenReturn(client);
        when(client.fetchFieldsData(eq(db), eq(OperationsEnum.FIELDS), anyString()))
                .thenReturn(CommonResponseObject.buildResponse(true, "ok", "text", 200, null));
        MockMultipartFile file = workbook(new Object[][] {{"txns"}, {"h"}, {"a", "b", "string"}});

        assertThatThrownBy(() -> service.parseExcel(file, "P", 1, db, List.of("txns")))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void applyTemplateDefaultsValidatesTheActionAndCreatesDefaultTemplatesPerFormat() {
        assertThatThrownBy(() -> service.applyTemplateDefaults(null, SaveAction.AUTO_SAVE))
                .isInstanceOf(ValidationException.class);

        SystemConfiguration noFormats = new SystemConfiguration();
        noFormats.setProductName("RIDES");
        noFormats.setStepsCompleted(5);
        assertThatThrownBy(() -> service.applyTemplateDefaults(noFormats, SaveAction.FINAL_SUBMIT))
                .isInstanceOf(ValidationException.class);
        noFormats.setStepsCompleted(1);
        service.applyTemplateDefaults(noFormats, SaveAction.FINAL_SUBMIT);
        service.applyTemplateDefaults(noFormats, SaveAction.AUTO_SAVE);
        verify(templateConfigRepository, never()).create(any());

        SystemConfiguration config = new SystemConfiguration();
        config.setProductName("RIDES");
        config.setStepsCompleted(5);
        config.setReportFormat(List.of(ReportFormatEnum.PDF, ReportFormatEnum.XLSX, ReportFormatEnum.CSV));
        FileUploadMetadata logo = new FileUploadMetadata();
        logo.setFilePath("/logo.png");
        when(fileUploadMetadataRepository.findByProductName("DEFAULT")).thenReturn(Optional.of(logo));
        when(templateConfigRepository.findByProductNameAndReportFormatNotDeleted(eq("RIDES"), any()))
                .thenReturn(Optional.empty());
        when(templateConfigRepository.create(any(TemplateConfig.class))).thenAnswer(i -> i.getArgument(0));

        service.applyTemplateDefaults(config, SaveAction.FINAL_SUBMIT);

        ArgumentCaptor<TemplateConfig> created = ArgumentCaptor.forClass(TemplateConfig.class);
        verify(templateConfigRepository, org.mockito.Mockito.times(2)).create(created.capture());
        TemplateConfig pdf = created.getAllValues().get(0);
        assertThat(pdf.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
        assertThat(pdf.getLogoPath()).isEqualTo("/logo.png");
        assertThat(pdf.getTemplateCode()).startsWith("RIDES");
        assertThat(pdf.getActive()).isTrue();
        TemplateConfig xlsx = created.getAllValues().get(1);
        assertThat(xlsx.getReportFormat()).isEqualTo(ReportFormatEnum.XLSX);
        assertThat(xlsx.getIsDeleted()).isFalse();
    }

    @Test
    void applyTemplateDefaultsOverridesAnExistingTemplateAndBumpsItsVersion() {
        SystemConfiguration config = new SystemConfiguration();
        config.setProductName("RIDES");
        config.setReportFormat(List.of(ReportFormatEnum.PDF, ReportFormatEnum.XLSX));
        TemplateConfig existingPdf = new TemplateConfig();
        existingPdf.setVersion(3);
        existingPdf.setTemplateCode("KEEP_ME");
        TemplateConfig existingXlsx = new TemplateConfig();
        existingXlsx.setVersion(1);
        when(templateConfigRepository.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF))
                .thenReturn(Optional.of(existingPdf));
        when(templateConfigRepository.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.XLSX))
                .thenReturn(Optional.of(existingXlsx));
        when(fileUploadMetadataRepository.findByProductName("DEFAULT")).thenReturn(Optional.empty());

        service.applyTemplateDefaults(config, SaveAction.AUTO_SAVE);

        assertThat(existingPdf.getVersion()).isEqualTo(4);
        assertThat(existingPdf.getTemplateCode()).isEqualTo("KEEP_ME");
        assertThat(existingXlsx.getVersion()).isEqualTo(2);
        assertThat(existingXlsx.getTemplateCode()).isNotBlank();
        verify(templateConfigRepository).updateWithSync(existingPdf);
        verify(templateConfigRepository).updateWithSync(existingXlsx);
    }

    @Test
    void syncTemplatesSoftDeletesRemovedFormatsAndCreatesAddedOnes() {
        SystemConfiguration before = new SystemConfiguration();
        before.setProductName("RIDES");
        before.setReportFormat(List.of(ReportFormatEnum.CSV, ReportFormatEnum.XLSX));
        SystemConfiguration after = new SystemConfiguration();
        after.setProductName("RIDES");
        after.setReportFormat(List.of(ReportFormatEnum.PDF, ReportFormatEnum.CSV));
        TemplateConfig xlsx = new TemplateConfig();
        xlsx.setActive(true);
        when(templateConfigRepository.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.XLSX))
                .thenReturn(Optional.of(xlsx));
        when(templateConfigRepository.findByProductNameAndReportFormatNotDeleted("RIDES", ReportFormatEnum.PDF))
                .thenReturn(Optional.empty());
        when(fileUploadMetadataRepository.findByProductName("DEFAULT")).thenReturn(Optional.empty());

        service.syncTemplatesWithReportFormats(before, after);

        assertThat(xlsx.getIsDeleted()).isTrue();
        assertThat(xlsx.getActive()).isFalse();
        verify(templateConfigRepository).updateWithSync(xlsx);
        ArgumentCaptor<TemplateConfig> created = ArgumentCaptor.forClass(TemplateConfig.class);
        verify(templateConfigRepository).create(created.capture());
        assertThat(created.getValue().getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
    }

    @Test
    void syncTemplatesHandlesNullFormatListsAndMissingTemplates() {
        SystemConfiguration before = new SystemConfiguration();
        before.setProductName("P");
        before.setReportFormat(List.of(ReportFormatEnum.XLSX));
        SystemConfiguration after = new SystemConfiguration();
        after.setProductName("P");
        when(templateConfigRepository.findByProductNameAndReportFormatNotDeleted("P", ReportFormatEnum.XLSX))
                .thenReturn(Optional.empty());

        service.syncTemplatesWithReportFormats(before, after);
        service.syncTemplatesWithReportFormats(after, after);

        verify(templateConfigRepository, never()).updateWithSync(any());
    }
}
