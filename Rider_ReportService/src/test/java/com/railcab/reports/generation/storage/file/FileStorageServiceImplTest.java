package com.railcab.reports.generation.storage.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.exceptions.DatabaseException;
import com.railcab.reports.exceptions.InvalidDataException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.generation.storage.exception.FileStorageException;
import com.railcab.reports.generation.storage.exception.InvalidFileFormatException;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.sun.net.httpserver.HttpServer;

class FileStorageServiceImplTest {

    private HttpServer dms;
    private FileUploadMetadataRepository repository;
    private FileStorageServiceImpl service;

    @BeforeEach
    void setUp() throws IOException {
        dms = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        dms.createContext("/api/file/download/ok.txt", exchange -> {
            byte[] body = "hello".getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        dms.createContext("/api/file/download/broken.txt", exchange -> {
            byte[] body = "dms exploded".getBytes();
            exchange.sendResponseHeaders(500, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        dms.start();
        repository = mock(FileUploadMetadataRepository.class);
        service = new FileStorageServiceImpl("uploads", WebClient.builder(), "http://127.0.0.1:" + dms.getAddress().getPort(),
                repository);
    }

    @AfterEach
    void tearDown() {
        dms.stop(0);
    }

    private static FileUploadMetadata metadata(FileStatusEnum status) {
        FileUploadMetadata m = new FileUploadMetadata();
        m.setFileName("ok.txt");
        m.setFileStatus(status);
        return m;
    }

    @Test
    void storingValidatesTheRequestFileNameAndProduct() {
        MockMultipartFile file = new MockMultipartFile("file", "a.csv", "text/csv", "x".getBytes());
        CommonRequestObject withProduct = CommonRequestObject.buildRequest(true, null, Map.of("productName", "RIDES"));

        assertThatThrownBy(() -> service.storeFile(null, file)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.storeFile(new CommonRequestObject(), file))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.storeFile(withProduct, null)).isInstanceOf(InvalidFileFormatException.class);
        assertThatThrownBy(() -> service.storeFile(withProduct, new MockMultipartFile("f", "a.csv", "t", new byte[0])))
                .isInstanceOf(InvalidFileFormatException.class);
        assertThatThrownBy(() -> service.storeFile(CommonRequestObject.buildRequest(true, null, "text"), file))
                .isInstanceOf(InvalidDataException.class);
        assertThatThrownBy(() -> service.storeFile(CommonRequestObject.buildRequest(true, null, Map.of("x", 1)), file))
                .isInstanceOf(InvalidDataException.class);
        MockMultipartFile traversal = new MockMultipartFile("file", "../evil.csv", "text/csv", "x".getBytes());
        assertThatThrownBy(() -> service.storeFile(withProduct, traversal)).isInstanceOf(InvalidFileFormatException.class);
    }

    @Test
    void downloadsRequireReadyFilesWithMetadata() throws IOException {
        assertThatThrownBy(() -> service.downloadFileIfAllowed(" ")).isInstanceOf(IllegalArgumentException.class);

        when(repository.findByFileName("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.downloadFileIfAllowed("none")).isInstanceOf(ResourceNotFoundException.class);

        when(repository.findByFileName("db")).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.downloadFileIfAllowed("db")).isInstanceOf(DatabaseException.class);

        when(repository.findByFileName("uploading")).thenReturn(Optional.of(metadata(FileStatusEnum.UPLOADED)));
        assertThatThrownBy(() -> service.downloadFileIfAllowed("uploading")).isInstanceOf(AccessDeniedException.class);

        when(repository.findByFileName("ok.txt")).thenReturn(Optional.of(metadata(FileStatusEnum.GENERATED)));
        Resource resource = service.downloadFileIfAllowed("ok.txt");
        assertThat(resource.getInputStream().readAllBytes()).isEqualTo("hello".getBytes());
        assertThat(resource.getFilename()).isEqualTo("ok.txt");

        when(repository.findByFileName("broken.txt")).thenReturn(Optional.of(metadata(FileStatusEnum.GENERATED)));
        assertThatThrownBy(() -> service.downloadFileIfAllowed("broken.txt")).isInstanceOf(FileStorageException.class);
    }

    @Test
    void loadingRejectsBlankAndTraversingNames() {
        assertThatThrownBy(() -> service.loadFileAsResource(null)).isInstanceOf(IllegalArgumentException.class);
        for (String bad : List.of("../x", "a/b", "a\\b")) {
            assertThatThrownBy(() -> service.loadFileAsResource(bad)).isInstanceOf(FileStorageException.class)
                    .hasCauseInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void multipartLoadingReadsTheWholeFile() {
        MultipartFile file = service.loadFileAsMultipartFile("ok.txt");

        assertThat(file.getSize()).isEqualTo(5);
        assertThat(file.getOriginalFilename()).isEqualTo("ok.txt");
        assertThatThrownBy(() -> service.loadFileAsMultipartFile(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.loadFileAsMultipartFile("broken.txt")).isInstanceOf(FileStorageException.class);
        assertThatThrownBy(() -> service.loadFileAsMultipartFile("../x")).isInstanceOf(FileStorageException.class);
    }

    @Test
    void metadataListsArePagedAndFailuresTranslated() {
        assertThatThrownBy(() -> service.getAllReportMetadata(null)).isInstanceOf(IllegalArgumentException.class);

        when(repository.findAllByCommunicationChannelIn(anyList()))
                .thenReturn(List.of(metadata(null), metadata(null), metadata(null)));
        Page<FileUploadMetadata> page = service.getAllReportMetadata(PageRequest.of(1, 2));
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(3);

        when(repository.findAllByCommunicationChannelIn(anyList())).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.getAllReportMetadata(PageRequest.of(0, 2))).isInstanceOf(DatabaseException.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("x")).when(repository)
                .findAllByCommunicationChannelIn(anyList());
        assertThatThrownBy(() -> service.getAllReportMetadata(PageRequest.of(0, 2)))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void trustedFilesMustExistAndBeReadable(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("trusted.txt"), "ok");

        assertThat(service.loadTrustedFile(file.toString()).exists()).isTrue();
        assertThatThrownBy(() -> service.loadTrustedFile(dir.resolve("missing.txt").toString()))
                .isInstanceOf(FileStorageException.class).hasCauseInstanceOf(ResourceNotFoundException.class);
    }
}
