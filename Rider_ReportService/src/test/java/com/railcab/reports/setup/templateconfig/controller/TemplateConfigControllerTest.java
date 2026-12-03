package com.railcab.reports.setup.templateconfig.controller;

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
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;

class TemplateConfigControllerTest {

    private TemplateConfigService service;
    private ArchivalSearchService archival;
    private TemplateConfigController controller;

    @BeforeEach
    void setUp() {
        service = mock(TemplateConfigService.class);
        archival = mock(ArchivalSearchService.class);
        controller = new TemplateConfigController(service, archival);
    }

    private static CommonRequestObject request(Object body) {
        return CommonRequestObject.buildRequest(true, null, body);
    }

    @Test
    void creatingRequiresATemplateName() {
        when(service.create(any())).thenReturn(new TemplateConfig());

        assertThat(controller.create(request(Map.of("templateName", "T"))).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThatThrownBy(() -> controller.create(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.create(request(null))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.create(request(Map.of("templateName", " "))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.create(request(Map.of("description", "d"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inquiryUpdateAndDeleteRequireAnId() {
        when(service.getById("t1")).thenReturn(new TemplateConfig());
        when(service.update(any())).thenReturn(new TemplateConfig());
        when(service.deleteById("t1")).thenReturn(new TemplateConfig());
        Map<String, Object> withId = Map.of("id", "t1");
        Map<String, Object> blankId = Map.of("id", " ");

        assertThat(controller.getById(request(withId)).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.update(request(withId)).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.delete(request(withId)).getStatusCode()).isEqualTo(HttpStatus.OK);
        for (CommonRequestObject bad : new CommonRequestObject[] { null, request(null), request(blankId) }) {
            assertThatThrownBy(() -> controller.getById(bad)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> controller.update(bad)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> controller.delete(bad)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void searchTargetsTheTemplateCollection() {
        when(archival.search(any())).thenReturn(new ArchivalSearchResponse());

        ResponseEntity<?> response = controller.search(request(Map.of("searchField", "x")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(archival).search(any());
    }

    @Test
    void listingFallsBackToDefaultsForInvalidPaging() {
        when(service.getAll(any())).thenReturn(new PageImpl<>(List.of()));
        CommonRequestObject paged = request(null);
        paged.setPage(2);
        paged.setSize(10);
        controller.getAll(paged);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).getAll(pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(10);

        CommonRequestObject bad = request(null);
        bad.setPage(-5);
        bad.setSize(999999);
        controller.getAll(bad);
        controller.getAll(request(null));
        assertThatThrownBy(() -> controller.getAll(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void previewsAreStreamedWithAFormatSpecificName() throws Exception {
        when(service.generatePreview(any())).thenReturn(new byte[] { 1, 2, 3 });

        ResponseEntity<byte[]> pdf = controller.generatePreview(request(Map.of("reportFormat", ReportFormatEnum.PDF.name())));
        ResponseEntity<byte[]> xlsx = controller.generatePreview(request(Map.of("reportFormat", "XLSX")));
        ResponseEntity<byte[]> none = controller.generatePreview(request(Map.of("templateName", "T")));

        assertThat(pdf.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(pdf.getBody()).hasSize(3);
        assertThat(pdf.getHeaders().getFirst("Content-Disposition")).contains("inline");
        assertThat(xlsx.getHeaders().getFirst("Content-Disposition"))
                .isNotEqualTo(pdf.getHeaders().getFirst("Content-Disposition"));
        assertThat(none.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void previewsHandleEmptyInvalidAndFailingGeneration() throws Exception {
        assertThat(controller.generatePreview(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.generatePreview(request(null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        when(service.generatePreview(any())).thenReturn(new byte[0]);
        assertThat(controller.generatePreview(request(Map.of("templateName", "T"))).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        when(service.generatePreview(any())).thenReturn(null);
        assertThat(controller.generatePreview(request(Map.of("templateName", "T"))).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);

        when(service.generatePreview(any())).thenThrow(new IllegalStateException("render"));
        assertThat(controller.generatePreview(request(Map.of("templateName", "T"))).getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void rollbackNeedsATemplateAndAPositiveVersion() {
        when(service.rollbackTemplate("t1", 2)).thenReturn(new TemplateConfig());

        assertThat(controller.rollbackTemplate("t1", 2).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> controller.rollbackTemplate(" ", 2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.rollbackTemplate(null, 2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.rollbackTemplate("t1", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.rollbackTemplate("t1", null)).isInstanceOf(IllegalArgumentException.class);
    }
}
