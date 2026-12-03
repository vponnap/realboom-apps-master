package com.matrimonial.api.service.storage;

import com.matrimonial.api.config.DmsProperties;
import com.matrimonial.api.exception.DocumentRejectedException;
import com.railcab.resilient.DownstreamUnavailableException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Uploads to DMS: the optional documentType part, and how DMS refusals reach the caller. Runs against a local HTTP stub. */
class DmsClientTest {

    private static final String OK = "{\"success\":true,\"responseObject\":{\"id\":\"doc-1\",\"category\":\"matrimony-media\","
            + "\"ownerId\":\"u1\",\"storedFileName\":\"f.jpg\",\"scanStatus\":\"CLEAN\"}}";

    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastTenant = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String responseBody = OK;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/dms/documents", exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            lastTenant.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private DmsClient client(DmsProperties properties) {
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        return new DmsClient(properties);
    }

    private DmsProperties mapped(DmsUploadPurpose purpose, String code) {
        DmsProperties properties = new DmsProperties();
        properties.getDocumentTypes().put(purpose, code);
        return properties;
    }

    private static boolean hasPart(String body, String name) {
        return body.contains("name=\"" + name + "\"");
    }

    @Test
    void theKeyDmsReportsIsTheOneUsedNotAKeyBuiltFromTheParts() {
        responseBody = "{\"success\":true,\"responseObject\":{\"id\":\"doc-1\",\"category\":\"matrimony-media\","
                + "\"ownerId\":\"u1\",\"storedFileName\":\"f.jpg\",\"scanStatus\":\"CLEAN\","
                + "\"objectKey\":\"org-1/matrimony-media/PROFILE_PHOTO/u1/f.jpg\"}}";

        DmsClient.Uploaded uploaded = client(new DmsProperties()).upload("u1", "file.jpg", "image/jpeg", new byte[] {1}, null);

        assertThat(uploaded.objectKey()).isEqualTo("org-1/matrimony-media/PROFILE_PHOTO/u1/f.jpg");
    }

    @Test
    void aDmsThatDoesNotReportAKeyStillGetsTheOlderShapeRebuilt() {
        DmsClient.Uploaded uploaded = client(new DmsProperties()).upload("u1", "file.jpg", "image/jpeg", new byte[] {1}, null);

        assertThat(uploaded.objectKey()).isEqualTo("matrimony-media/u1/f.jpg");
    }

    @Test
    void theConfiguredOrganizationIsSentSoDmsCanFindTheType() {
        DmsProperties properties = mapped(DmsUploadPurpose.PROFILE_PHOTO, "PROFILE_PHOTO");
        properties.setTenantId("org-1");
        client(properties).upload("u1", "file.jpg", "image/jpeg", new byte[] {1}, DmsUploadPurpose.PROFILE_PHOTO);

        assertThat(lastTenant.get()).isEqualTo("org-1");
    }

    @Test
    void noOrganizationHeaderIsSentWhenNoneIsConfigured() {
        client(new DmsProperties()).upload("u1", "file.jpg", "image/jpeg", new byte[] {1});

        assertThat(lastTenant.get()).isNull();
    }

    @Test
    void aMappedPurposeSendsTheDocumentTypePart() {
        DmsClient.Uploaded uploaded = client(mapped(DmsUploadPurpose.PROFILE_PHOTO, "PROFILE_PHOTO"))
                .upload("u1", "file.jpg", "image/jpeg", new byte[] {1, 2}, DmsUploadPurpose.PROFILE_PHOTO);

        assertThat(uploaded.documentId()).isEqualTo("doc-1");
        assertThat(hasPart(lastBody.get(), "documentType")).isTrue();
        assertThat(lastBody.get()).contains("PROFILE_PHOTO");
        assertThat(hasPart(lastBody.get(), "category")).isTrue();
    }

    @Test
    void anUnmappedPurposeSendsExactlyWhatItSentBefore() {
        client(mapped(DmsUploadPurpose.PROFILE_PHOTO, "PROFILE_PHOTO"))
                .upload("u1", "file.jpg", "image/jpeg", new byte[] {1, 2}, DmsUploadPurpose.MESSAGE_ATTACHMENT);

        assertThat(hasPart(lastBody.get(), "documentType")).isFalse();
        assertThat(hasPart(lastBody.get(), "file") && hasPart(lastBody.get(), "category") && hasPart(lastBody.get(), "ownerId")).isTrue();
    }

    @Test
    void aBlankMappingAndTheOldSignatureSendNoDocumentType() {
        client(mapped(DmsUploadPurpose.PROFILE_PHOTO, " ")).upload("u1", "file.jpg", "image/jpeg", new byte[] {1}, DmsUploadPurpose.PROFILE_PHOTO);
        assertThat(hasPart(lastBody.get(), "documentType")).isFalse();

        client(mapped(DmsUploadPurpose.PROFILE_PHOTO, "PROFILE_PHOTO")).upload("u1", "file.jpg", "image/jpeg", new byte[] {1});
        assertThat(hasPart(lastBody.get(), "documentType")).isFalse();
    }

    @Test
    void aRefusalFromDmsReachesTheCallerAsAClientErrorWithDmsMessage() {
        status = 400;
        responseBody = "{\"success\":false,\"message\":\"Document type PROFILE_PHOTO is not active\",\"errorCode\":\"X\"}";

        assertThatThrownBy(() -> client(mapped(DmsUploadPurpose.PROFILE_PHOTO, "PROFILE_PHOTO"))
                .upload("u1", "file.jpg", "image/jpeg", new byte[] {1}, DmsUploadPurpose.PROFILE_PHOTO))
                .isInstanceOfSatisfying(DocumentRejectedException.class, e -> {
                    assertThat(e.getHttpStatus().value()).isEqualTo(400);
                    assertThat(e.getErrorCode()).isEqualTo("DOCUMENT_REJECTED");
                    assertThat(e.getMessage()).isEqualTo("Document type PROFILE_PHOTO is not active");
                });
    }

    @Test
    void aRefusalWithoutAReadableMessageGetsAGenericOneNotTheRawBody() {
        status = 400;
        responseBody = "<html>stack trace at com.railcab.dms.Internal</html>";

        assertThatThrownBy(() -> client(new DmsProperties()).upload("u1", "file.jpg", "image/jpeg", new byte[] {1}))
                .isInstanceOfSatisfying(DocumentRejectedException.class,
                        e -> assertThat(e.getMessage()).isEqualTo(DmsClient.DEFAULT_REJECTION_MESSAGE));
    }

    @Test
    void whenDmsCannotScanTheFileTheCallerSeesServiceUnavailable() {
        status = 503;
        responseBody = "{\"success\":false,\"message\":\"Virus scan unavailable\"}";

        assertThatThrownBy(() -> client(new DmsProperties()).upload("u1", "file.jpg", "image/jpeg", new byte[] {1}))
                .isInstanceOf(DownstreamUnavailableException.class);
    }
}
