package com.railcab.reports.generation.storage.dms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.sun.net.httpserver.HttpServer;

class DmsUploadServiceImplTest {

    private HttpServer server;
    private final AtomicReference<String> responseBody = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private FileUploadMetadataRepository repository;
    private DmsUploadServiceImpl service;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/file/upload", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes()));
            String body = responseBody.get() == null ? "" : responseBody.get();
            byte[] bytes = body.getBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        repository = mock(FileUploadMetadataRepository.class);
        service = new DmsUploadServiceImpl(WebClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort(),
                repository);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private static MockMultipartFile file() {
        return new MockMultipartFile("file", "report.csv", "text/csv", "a,b".getBytes());
    }

    @Test
    void successfulUploadsStoreTheDocumentMetadata() {
        responseBody.set("{\"success\":true,\"object\":{\"name\":\"stored.csv\",\"title\":\"T\",\"versionId\":\"v1\"}}");

        CommonResponseObject response = service.uploadFile(file(), "RIDES", "fallback.csv");

        assertThat(response.isSuccess()).isTrue();
        ArgumentCaptor<FileUploadMetadata> saved = ArgumentCaptor.forClass(FileUploadMetadata.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getFileName()).isEqualTo("stored.csv");
        assertThat(saved.getValue().getVersionId()).isEqualTo("v1");
        assertThat(saved.getValue().getProductName()).isEqualTo("RIDES");
        assertThat(saved.getValue().getFileStatus()).isEqualTo(FileStatusEnum.UPLOADED);
        assertThat(requestBody.get()).contains("RIDES").contains("hash");
    }

    @Test
    void aStatusOnlyResponseWithoutAnObjectIsAccepted() {
        responseBody.set("{\"status\":\"SUCCESS\",\"name\":\"flat.csv\"}");

        CommonResponseObject response = service.uploadFile(file(), "RIDES", "f");

        assertThat(response.isSuccess()).isTrue();
        ArgumentCaptor<FileUploadMetadata> saved = ArgumentCaptor.forClass(FileUploadMetadata.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getFileName()).isEqualTo("flat.csv");
    }

    @Test
    void rejectedOrUnreachableUploadsReportAFailureAndStoreNothing() {
        responseBody.set("{\"success\":false,\"message\":\"quota exceeded\"}");
        CommonResponseObject rejected = service.uploadFile(file(), "RIDES", "f");
        assertThat(rejected.isSuccess()).isFalse();
        assertThat(rejected.getMessage()).contains("quota exceeded");

        responseBody.set("{\"success\":false}");
        assertThat(service.uploadFile(file(), "RIDES", "f").getMessage()).contains("Unknown DMS error");

        responseBody.set("");
        assertThat(service.uploadFile(file(), "RIDES", "f").getMessage()).contains("empty response");

        responseStatus.set(500);
        responseBody.set("dms exploded");
        assertThat(service.uploadFile(file(), "RIDES", "f").getMessage()).contains("DMS service not responding");

        verify(repository, never()).save(any());
    }

    @Test
    void emptyFilesAreRejectedBeforeAnyRemoteCall() {
        CommonResponseObject empty = service
                .uploadFile(new MockMultipartFile("file", "x.csv", "text/csv", new byte[0]), "RIDES", "x.csv");
        CommonResponseObject missing = service.uploadFile(null, "RIDES", "x.csv");

        assertThat(empty.isSuccess()).isFalse();
        assertThat(missing.getMessage()).contains("File is empty or null");
        assertThat(requestBody.get()).isNull();
    }

    @Test
    void theSha512OfTheContentIsCalculated() throws Exception {
        assertThat(service.generateSHA512(file())).hasSize(128).isEqualTo(service.generateSHA512(file()));
        assertThat(new ObjectMapper().readTree("{}")).isNotNull();
    }
}
