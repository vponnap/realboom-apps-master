package com.railcab.reports.setup.customfield.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigService;
import com.railcab.reports.util.HelperUtil;

class CustomFieldConfigControllerTest {

    private CustomFieldConfigService service;
    private ArchivalSearchService archival;
    private CustomFieldConfigController controller;

    @BeforeEach
    void setUp() {
        service = mock(CustomFieldConfigService.class);
        archival = mock(ArchivalSearchService.class);
        controller = new CustomFieldConfigController(service, mock(HelperUtil.class), archival);
    }

    private static CommonRequestObject request(Object body) {
        return CommonRequestObject.buildRequest(true, null, body);
    }

    @Test
    void savingAndUpdatingDelegateToTheService() {
        when(service.saveCustomConfigs(any())).thenReturn(new CustomFieldConfig());
        when(service.updateCustomConfig(any())).thenReturn(new CustomFieldConfig());

        assertThat(controller.saveCustomFieldMappings(request(Map.of("productName", "P"))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(controller.updateCustomFieldMappings(request(Map.of("id", "1"))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        verify(service).saveCustomConfigs(any());
        verify(service).updateCustomConfig(any());
    }

    @Test
    void inquiryAndDeletionNeedAnId() {
        when(service.getConfigById("1")).thenReturn(new CustomFieldConfig());
        when(service.deleteConfigById("1")).thenReturn(new CustomFieldConfig());

        assertThat(controller.getCustomMappings(request(Map.of("id", "1"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.deleteCustomConfig(request(Map.of("id", "1"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> controller.getCustomMappings(request(Map.of("id", " "))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getCustomMappings(request(Map.of("productName", "x"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.deleteCustomConfig(request(Map.of("id", " "))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.deleteCustomConfig(request(Map.of("productName", "x"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void searchAndListReturnWhatTheServicesFind() {
        when(archival.search(any())).thenReturn(new ArchivalSearchResponse());
        when(service.getAllConfigs()).thenReturn(List.of(new CustomFieldConfig()));

        assertThat(controller.search(request(Map.of("searchField", "x"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<CommonResponseObject> all = controller.getAllCustomMappings();
        assertThat(all.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List<?>) all.getBody().getResponseObject()).hasSize(1);
    }

    @Test
    void sourceCollectionsAreDistinctAndNonBlank() {
        CustomFieldConfig config = new CustomFieldConfig();
        config.setCustomFieldConfigData(List.of(data("orders"), data("orders"), data(" "), data(null), data("users")));
        when(service.getConfigByProductName("RIDES")).thenReturn(config);

        ResponseEntity<CommonResponseObject> response = controller
                .getSourceCollectionsByProductName(request(Map.of("productName", "RIDES")));

        Map<?, ?> body = (Map<?, ?>) response.getBody().getResponseObject();
        assertThat(body.values().iterator().next()).isEqualTo(List.of("orders", "users"));
        assertThatThrownBy(() -> controller.getSourceCollectionsByProductName(request(Map.of("productName", " "))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getSourceCollectionsByProductName(request(Map.of("x", "y"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static CustomFieldConfigData data(String collection) {
        CustomFieldConfigData data = new CustomFieldConfigData();
        data.setSourceCollection(collection);
        return data;
    }

    @Test
    void fieldLookupNeedsProductAndCollection() {
        when(service.getFieldsByProductAndCollection("RIDES", "orders")).thenReturn(Map.of("f", 1));

        assertThat(controller.getFieldsByProductAndCollection(
                request(Map.of("productName", "RIDES", "collectionName", "orders"))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> controller
                .getFieldsByProductAndCollection(request(Map.of("collectionName", "orders"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller
                .getFieldsByProductAndCollection(request(Map.of("productName", "RIDES", "collectionName", " "))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.getFieldsByProductAndCollection(request(Map.of("productName", " "))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
