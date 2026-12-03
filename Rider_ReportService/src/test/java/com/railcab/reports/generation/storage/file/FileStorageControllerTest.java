package com.railcab.reports.generation.storage.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.ExternalSystemException;
import com.railcab.reports.generation.storage.dms.DmsUploadService;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.s3.S3Service;

class FileStorageControllerTest {

    private FileStorageService storage;
    private DmsUploadService dms;
    private FileStorageController controller;

    @BeforeEach
    void setUp() {
        storage = mock(FileStorageService.class);
        dms = mock(DmsUploadService.class);
        controller = new FileStorageController(storage, mock(S3Service.class), dms);
    }

    private static CommonRequestObject request(Object body) {
        return CommonRequestObject.buildRequest(true, null, body);
    }

    @Test
    void uploadsAreForwardedToTheDocumentService() {
        MockMultipartFile file = new MockMultipartFile("file", "a.csv", "text/csv", "x".getBytes());
        when(dms.uploadFile(any(), eq("RIDES"), any()))
                .thenReturn(CommonResponseObject.buildResponse(true, "ok", Map.of("id", "d1"), 200, null));

        ResponseEntity<CommonResponseObject> response = controller.uploadFile(file, "RIDES");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().getResponseObject()).isEqualTo(Map.of("id", "d1"));
    }

    @Test
    void uploadsRequireAProductAndANonEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.csv", "text/csv", "x".getBytes());
        MockMultipartFile empty = new MockMultipartFile("file", "a.csv", "text/csv", new byte[0]);

        assertThatThrownBy(() -> controller.uploadFile(file, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.uploadFile(file, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.uploadFile(null, "RIDES")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.uploadFile(empty, "RIDES")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void documentServiceFailuresSurfaceAsExternalSystemErrors() {
        MockMultipartFile file = new MockMultipartFile("file", "a.csv", "text/csv", "x".getBytes());
        when(dms.uploadFile(any(), any(), any()))
                .thenReturn(CommonResponseObject.buildResponse(false, "dms down", null, 502, null));

        assertThatThrownBy(() -> controller.uploadFile(file, "RIDES")).isInstanceOf(ExternalSystemException.class)
                .hasMessageContaining("dms down");
    }

    @Test
    void downloadsReturnTheFileAsAnAttachment() {
        Resource resource = new ByteArrayResource("data".getBytes()) {
            @Override
            public String getFilename() {
                return "r.csv";
            }
        };
        when(storage.downloadFileIfAllowed("r.csv")).thenReturn(resource);

        ResponseEntity<Resource> response = controller.downloadFile(request(Map.of("fileName", "r.csv")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM);
        assertThat(response.getHeaders().getFirst("Content-Disposition")).contains("r.csv");
    }

    @Test
    void downloadsRequireAFileName() {
        assertThatThrownBy(() -> controller.downloadFile(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.downloadFile(request(null))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.downloadFile(request(Map.of("fileName", " "))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.downloadFile(request(Map.of("other", "x"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listingClampsPaging() {
        Page<FileUploadMetadata> page = new PageImpl<>(List.of());
        when(storage.getAllReportMetadata(any(Pageable.class))).thenReturn(page);
        CommonRequestObject paged = request(null);
        paged.setPage(1);
        paged.setSize(100000);
        CommonRequestObject bad = request(null);
        bad.setPage(-1);
        bad.setSize(0);

        assertThat(controller.getAll(paged).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.getAll(bad).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.getAll(request(null)).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThatThrownBy(() -> controller.getAll(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
