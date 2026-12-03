package com.railcab.reports.setup.systemconfig.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.factory.DataSourceFactory;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.setup.customfield.dto.CustomFieldExcelUploadResponse;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.service.SystemConfigurationService;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;

class SystemConfigurationControllerTest {

    private SystemConfigurationService service;
    private CustomFieldConfigService customFields;
    private TemplateConfigService templates;
    private ReportsConfigurationService reports;
    private DataSourceFactory factory;
    private ArchivalSearchService archival;
    private SystemConfigurationController controller;

    @BeforeEach
    void setUp() {
        service = mock(SystemConfigurationService.class);
        customFields = mock(CustomFieldConfigService.class);
        templates = mock(TemplateConfigService.class);
        reports = mock(ReportsConfigurationService.class);
        factory = mock(DataSourceFactory.class);
        archival = mock(ArchivalSearchService.class);
        controller = new SystemConfigurationController(service, customFields, templates, reports, factory, archival);
    }

    private static CommonRequestObject request(Object payload) {
        CommonRequestObject r = new CommonRequestObject();
        r.setRequestObject(payload);
        return r;
    }

    private static CommonResponseObject body(ResponseEntity<?> response) {
        return (CommonResponseObject) response.getBody();
    }

    // ------------------------------------------------------------------ create / update

    @Test
    void createRequiresAPayloadAndAProductName() {
        assertThat(controller.create(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.create(request(null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.create(request(Map.of("productName", " "))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(service, never()).createOrUpdateSystemConfiguration(any(), any(), any());
    }

    @Test
    void createDelegatesWithTheActionAndEncryptionIndex() {
        SystemConfiguration created = new SystemConfiguration();
        created.setProductName("RIDES");
        when(service.createOrUpdateSystemConfiguration(any(), eq(SaveAction.FINAL_SUBMIT), eq("idx"))).thenReturn(created);
        CommonRequestObject req = request(Map.of("productName", "RIDES"));
        req.setAction(SaveAction.FINAL_SUBMIT);
        req.setUpdEncryptionIndex("idx");

        ResponseEntity<CommonResponseObject> response = controller.create(req);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(body(response).getResponseObject()).isSameAs(created);
    }

    @Test
    void updateRequiresAPayloadAndAnId() {
        assertThat(controller.update(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.update(request(null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.update(request(Map.of("productName", "RIDES"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        SystemConfiguration updated = new SystemConfiguration();
        when(service.update(eq("id-1"), any(), any(), any())).thenReturn(updated);
        assertThat(controller.update(request(Map.of("id", "id-1"))).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ------------------------------------------------------------------ reads

    @Test
    void getAllClampsPagingToSaneValues() {
        when(service.getAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        CommonRequestObject req = request(Map.of());
        req.setPage(-1);
        req.setSize(100000);

        assertThat(controller.getAll(req).getStatusCode()).isEqualTo(HttpStatus.OK);

        req.setPage(2);
        req.setSize(5);
        controller.getAll(req);
        verify(service).getAll(PageRequest.of(2, 5));
    }

    @Test
    void getByIdHandlesBlankMissingAndFoundConfigurations() {
        assertThat(controller.getById(request(Map.of())).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        when(service.getById("missing", null)).thenReturn(Optional.empty());
        assertThat(controller.getById(request(Map.of("id", "missing"))).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        when(service.getById("id-1", "idx")).thenReturn(Optional.of(new SystemConfiguration()));
        CommonRequestObject req = request(Map.of("id", "id-1"));
        req.setUpdEncryptionIndex("idx");
        assertThat(controller.getById(req).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void searchTargetsTheSystemConfigurationCollection() {
        when(archival.search(any(ArchivalSearchRequest.class))).thenReturn(new ArchivalSearchResponse());

        ResponseEntity<CommonResponseObject> response = controller.search(request(Map.of("searchField", "productName",
                "searchValue", "ri", "collectionName", "ignored")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        org.mockito.ArgumentCaptor<ArchivalSearchRequest> sent = org.mockito.ArgumentCaptor
                .forClass(ArchivalSearchRequest.class);
        verify(archival).search(sent.capture());
        assertThat(sent.getValue().getCollectionName()).isEqualTo("C001");
    }

    @Test
    void productListsComeFromTheService() {
        when(service.getAllProductNames()).thenReturn(List.of());
        when(service.getAllFilteredProductNames()).thenReturn(List.of());
        assertThat(controller.getAllProductNames().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.getAllFilteredProductNames().getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ------------------------------------------------------------------ delete

    @Test
    void deleteValidatesTheEnvelopeAndTheId() {
        assertThat(controller.deleteSystemConfig(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.deleteSystemConfig(Map.of("other", 1)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        java.util.Map<String, Object> noRequestObject = new java.util.HashMap<>();
        noRequestObject.put("requestObject", null);
        assertThat(controller.deleteSystemConfig(noRequestObject).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.deleteSystemConfig(Map.of("requestObject", Map.of("x", 1))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.deleteSystemConfig(Map.of("requestObject", Map.of("id", " "))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        when(service.getById("unknown")).thenReturn(null);
        assertThat(controller.deleteSystemConfig(Map.of("requestObject", Map.of("id", "unknown"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void deletingAProductAlsoRemovesItsCustomFieldsTemplatesAndReports() {
        SystemConfiguration system = new SystemConfiguration();
        system.setProductName("RIDES");
        when(service.getById("id-1")).thenReturn(system);
        CustomFieldConfig custom = new CustomFieldConfig();
        custom.setId("cf-1");
        when(customFields.getConfigIfExistsByProductName("RIDES")).thenReturn(custom);
        TemplateConfig t1 = new TemplateConfig();
        t1.setId("t-1");
        TemplateConfig t2 = new TemplateConfig();
        t2.setId("t-2");
        when(templates.getTemplatesByProductName("RIDES")).thenReturn(List.of(t1, t2));
        ReportsConfiguration reportConfig = new ReportsConfiguration();
        reportConfig.setId("rc-1");
        when(reports.getConfigByProductName("RIDES")).thenReturn(reportConfig);
        when(service.deleteConfigById("id-1")).thenReturn(system);

        ResponseEntity<CommonResponseObject> response = controller
                .deleteSystemConfig(Map.of("requestObject", Map.of("id", "id-1")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(customFields).deleteConfigById("cf-1");
        verify(templates).deleteById("t-1");
        verify(templates).deleteById("t-2");
        verify(reports).deleteConfigById("rc-1");
    }

    @Test
    void deletingAProductWithNothingAttachedOnlyDeletesTheConfiguration() {
        SystemConfiguration system = new SystemConfiguration();
        system.setProductName("LONELY");
        when(service.getById("id-2")).thenReturn(system);
        when(templates.getTemplatesByProductName("LONELY")).thenReturn(List.of());

        controller.deleteSystemConfig(Map.of("requestObject", Map.of("id", "id-2")));

        verify(customFields, never()).deleteConfigById(anyString());
        verify(templates, never()).deleteById(anyString());
        verify(reports, never()).deleteConfigById(anyString());
        verify(service).deleteConfigById("id-2");

        when(templates.getTemplatesByProductName("LONELY")).thenReturn(null);
        controller.deleteSystemConfig(Map.of("requestObject", Map.of("id", "id-2")));
    }

    // ------------------------------------------------------------------ connection test

    private static CommonRequestObject connection(Map<String, Object> config) {
        return request(config);
    }

    @Test
    void connectionTestRejectsIncompleteDatabaseConfigurations() {
        assertThat(controller.testConnections(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.testConnections(request(null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.testConnections(connection(Map.of("databaseUri", "x"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> controller.testConnections(connection(Map.of("databaseProvider", "MONGO"))))
                .isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> controller.testConnections(connection(Map.of("databaseProvider", "DREMIO"))))
                .isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> controller.testConnections(connection(Map.of("databaseProvider", "DREMIO",
                "dremioDatabaseUri", "jdbc:x"))))
                .isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> controller.testConnections(connection(Map.of("databaseProvider", "DREMIO",
                "dremioDatabaseUri", "jdbc:x", "username", "u", "password", "p"))))
                .isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> controller.testConnections(connection(Map.of("databaseProvider", "SQL"))))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void connectionTestDelegatesToTheProviderClient() {
        UnifiedDataSourceClient client = mock(UnifiedDataSourceClient.class);
        when(factory.resolve(DatabaseProvidersEnum.MONGO)).thenReturn(client);
        when(factory.resolve(DatabaseProvidersEnum.DREMIO)).thenReturn(client);
        CommonResponseObject ok = CommonResponseObject.buildResponse(true, "ok", null, 200, null);
        when(client.TestData(any(DatabaseConfig.class), eq(OperationsEnum.TEST), any(), any())).thenReturn(ok);

        ResponseEntity<?> mongo = controller.testConnections(connection(Map.of("databaseProvider", "MONGO",
                "databaseUri", "mongodb://x")));
        ResponseEntity<?> dremio = controller.testConnections(connection(Map.of("databaseProvider", "DREMIO",
                "dremioDatabaseUri", "jdbc:x", "username", "u", "password", "p", "source", "src")));

        assertThat(mongo.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(dremio.getBody()).isSameAs(ok);
    }

    @Test
    void connectionTestWrapsAsynchronousFailures() {
        UnifiedDataSourceClient client = mock(UnifiedDataSourceClient.class);
        when(factory.resolve(DatabaseProvidersEnum.MONGO)).thenReturn(client);
        when(client.TestData(any(), any(), any(), any())).thenThrow(new CompletionException(new IllegalStateException("x")));

        assertThatThrownBy(() -> controller.testConnections(connection(Map.of("databaseProvider", "MONGO",
                "databaseUri", "mongodb://x")))).isInstanceOf(ServiceOperationException.class);
    }

    // ------------------------------------------------------------------ channels

    @Test
    void deliveryAndStorageChannelsAreListedPerProduct() {
        assertThat(controller.fetchDeliveryChannels(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.fetchStorageChannels(request(null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.fetchDeliveryChannels(request(Map.of("productName", " "))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.fetchStorageChannels(request(Map.of("other", "x"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        when(service.fetchDeliveryChannels("RIDES")).thenReturn(List.of("SMTP"));
        when(service.fetchStorageChannels("RIDES")).thenReturn(List.of("SFTP"));
        assertThat(controller.fetchDeliveryChannels(request(Map.of("productName", "RIDES"))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(controller.fetchStorageChannels(request(Map.of("productName", "RIDES"))).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        when(service.fetchDeliveryChannels("NONE")).thenReturn(List.of());
        when(service.fetchStorageChannels("NONE")).thenReturn(null);
        assertThat(controller.fetchDeliveryChannels(request(Map.of("productName", "NONE"))).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(controller.fetchStorageChannels(request(Map.of("productName", "NONE"))).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------------------------ provider validation

    @Test
    void providerValidationRoutesToStorageOrMailValidators() {
        assertThat(controller.validateConnection(null).getStatusCode()).isEqualTo(400);
        assertThat(controller.validateConnection(request(null)).getStatusCode()).isEqualTo(400);
        assertThat(controller.validateConnection(request(Map.of("host", "h"))).getStatusCode()).isEqualTo(400);

        when(service.mapToProviderClass(eq("NOPE"), any(ObjectMapper.class), any())).thenReturn(null);
        assertThat(controller.validateConnection(request(Map.of("provider", "nope"))).getStatusCode()).isEqualTo(400);

        CommonResponseObject storageOk = CommonResponseObject.buildResponse(true, "storage", null, 200, null);
        CommonResponseObject mailOk = CommonResponseObject.buildResponse(true, "mail", null, 200, null);
        when(service.mapToProviderClass(eq("SFTP"), any(ObjectMapper.class), any())).thenReturn(new FileStorageInfo());
        when(service.mapToProviderClass(eq("CLOUD"), any(ObjectMapper.class), any())).thenReturn(new FileStorageInfo());
        when(service.mapToProviderClass(eq("SMTP"), any(ObjectMapper.class), any())).thenReturn(new MailConfig());
        when(service.mapToProviderClass(eq("MAILGUN"), any(ObjectMapper.class), any())).thenReturn(new MailConfig());
        when(service.mapToProviderClass(eq("OTHER"), any(ObjectMapper.class), any())).thenReturn(new Object());
        when(service.validateStorage(any())).thenReturn(storageOk);
        when(service.validateMail(any())).thenReturn(mailOk);

        assertThat(controller.validateConnection(request(Map.of("provider", "sftp")))).isSameAs(storageOk);
        assertThat(controller.validateConnection(request(Map.of("provider", "cloud")))).isSameAs(storageOk);
        assertThat(controller.validateConnection(request(Map.of("provider", "smtp")))).isSameAs(mailOk);
        assertThat(controller.validateConnection(request(Map.of("provider", "mailgun")))).isSameAs(mailOk);
        assertThat(controller.validateConnection(request(Map.of("provider", "other"))).getStatusCode()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ rollback and reload

    @Test
    void rollbackValidatesItsArgumentsAndMapsFailures() {
        assertThat(controller.rollbackSystemConfig(" ", 1).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.rollbackSystemConfig("RIDES", null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.rollbackSystemConfig("RIDES", 0).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        when(service.rollbackSystemConfig("RIDES", 2)).thenReturn(new SystemConfiguration());
        assertThat(controller.rollbackSystemConfig("RIDES", 2).getStatusCode()).isEqualTo(HttpStatus.OK);

        when(service.rollbackSystemConfig("RIDES", 3)).thenThrow(new IllegalArgumentException("bad"));
        assertThat(controller.rollbackSystemConfig("RIDES", 3).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        when(service.rollbackSystemConfig("RIDES", 4)).thenThrow(new DataNotFoundException("none"));
        assertThat(controller.rollbackSystemConfig("RIDES", 4).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        when(service.rollbackSystemConfig("RIDES", 5)).thenThrow(new IllegalStateException("boom"));
        assertThat(controller.rollbackSystemConfig("RIDES", 5).getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void reloadingCustomFieldsReadsCollectionsFromTheDatabaseAndSavesTheSheet() throws Exception {
        assertThat(controller.reloadCustomFieldCollectionData(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.reloadCustomFieldCollectionData(request(null)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        UnifiedDataSourceClient client = mock(UnifiedDataSourceClient.class);
        when(factory.resolve(DatabaseProvidersEnum.MONGO)).thenReturn(client);
        MongoDataResponse collections = new MongoDataResponse();
        collections.setCollections(List.of("txns"));
        when(client.fetchCollectionsData(any(DatabaseConfig.class), eq(OperationsEnum.COLLECTIONS)))
                .thenReturn(CommonResponseObject.buildResponse(true, "ok", collections, 200, null));
        when(service.saveFromExcel(any(), eq("RIDES"), eq(1), any(), any())).thenReturn(new CustomFieldExcelUploadResponse());
        FileUploadMetadata sheet = new FileUploadMetadata();
        sheet.setProductName("RIDES");
        sheet.setFileName("fields.xlsx");
        Map<String, Object> payload = new ObjectMapper().convertValue(Map.of("databaseProvider", "MONGO", "databaseUri",
                "mongodb://x", "collectionFieldMetadata", Map.of("productName", "RIDES", "fileName", "fields.xlsx")), Map.class);

        ResponseEntity<CommonResponseObject> response = controller.reloadCustomFieldCollectionData(request(payload));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(service).saveFromExcel(any(), eq("RIDES"), eq(1), any(), eq(List.of("txns")));

        when(factory.resolve(DatabaseProvidersEnum.DREMIO)).thenThrow(new CompletionException(new IllegalStateException("x")));
        assertThatThrownBy(() -> controller.reloadCustomFieldCollectionData(request(Map.of("databaseProvider", "DREMIO"))))
                .isInstanceOf(ServiceOperationException.class);
    }
}
