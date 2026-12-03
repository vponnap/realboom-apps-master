package com.rider.workflowservice.integration.dms;

import com.rider.workflowservice.exception.BadGatewayException;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.testsupport.StubHttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DmsClient against a loopback stub of the document store: success, empty and every failure path. */
class DmsClientHttpTest {

    private static final String DOC = "{\"success\":true,\"responseObject\":{\"id\":\"d1\",\"category\":\"cat\",\"ownerId\":\"own\","
            + "\"originalFileName\":\"a.pdf\",\"storedFileName\":\"s.pdf\",\"contentType\":\"application/pdf\",\"sizeBytes\":3}}";

    private StubHttpServer dms;
    private DmsClient client;

    @BeforeEach
    void setUp() {
        dms = new StubHttpServer();
        client = new DmsClient(WebClient.builder().baseUrl(dms.url()).build(), 5_000, 5_000);
    }

    @AfterEach
    void tearDown() {
        dms.close();
    }

    @Test
    void uploadSendsTheFileWithTheCallersIdentityAndOrganization() {
        dms.respond("/documents", 200, DOC);

        DmsDocument stored = client.upload("cat", "own", new byte[]{1, 2, 3}, "a.pdf", "u1", " org-a ");

        assertEquals("d1", stored.id());
        StubHttpServer.Received request = dms.requests().get(0);
        assertEquals("POST", request.method());
        assertEquals("u1", request.headers().get("x-user-id"));
        assertEquals("INTERNAL_SERVICE", request.headers().get("x-user-role"));
        assertEquals("org-a", request.headers().get("x-tenant-id"));
        assertTrue(request.bodyText().contains("a.pdf"));
    }

    @Test
    void uploadWithoutCallerOrOrganizationOmitsThoseHeadersAndNamesAnUnnamedFile() {
        dms.respond("/documents", 200, DOC);

        client.upload("cat", "own", new byte[]{1}, " ", null);

        StubHttpServer.Received request = dms.requests().get(0);
        assertEquals(null, request.headers().get("x-user-id"));
        assertEquals(null, request.headers().get("x-tenant-id"));
        assertTrue(request.bodyText().contains("filename=\"upload\""));
    }

    @Test
    void uploadRefusesAnEmptyFileWithoutCallingTheStore() {
        assertThrows(BadGatewayException.class, () -> client.upload("c", "o", new byte[0], "a", "u"));
        assertThrows(BadGatewayException.class, () -> client.upload("c", "o", null, "a", "u"));
        assertEquals(0, dms.requests().size());
    }

    @Test
    void uploadFailuresAllSurfaceAsABadGateway() {
        dms.respond("/documents", 200, "{\"success\":true}");
        BadGatewayException empty = assertThrows(BadGatewayException.class, () -> client.upload("c", "o", new byte[]{1}, "a", "u"));
        assertTrue(empty.getMessage().contains("empty response"));

        dms.respond("/documents", 400, "bad category");
        BadGatewayException rejected = assertThrows(BadGatewayException.class, () -> client.upload("c", "o", new byte[]{1}, "a", "u"));
        assertTrue(rejected.getMessage().contains("rejected"));
        assertTrue(rejected.getMessage().contains("bad category"));

        dms.respond("/documents", 401, "");
        BadGatewayException unauthorized = assertThrows(BadGatewayException.class, () -> client.upload("c", "o", new byte[]{1}, "a", "u"));
        assertTrue(unauthorized.getMessage().contains("X-Gateway-Token"));
    }

    @Test
    void uploadToAnUnreachableStoreIsABadGateway() {
        DmsClient down = new DmsClient(WebClient.builder().baseUrl("http://127.0.0.1:1").build(), 1_000, 1_000);

        BadGatewayException e = assertThrows(BadGatewayException.class, () -> down.upload("c", "o", new byte[]{1}, "a", "u"));

        assertTrue(e.getMessage().contains("Unable to reach"));
    }

    @Test
    void metadataReturnsTheDocumentAndMapsMissingOnesToNotFound() {
        dms.respond("/documents/metadata/d1", 200, DOC);
        dms.respond("/documents/metadata/gone", 404, "{}");
        dms.respond("/documents/metadata/empty", 200, "{\"success\":true}");
        dms.respond("/documents/metadata/denied", 403, "no");

        assertEquals("s.pdf", client.metadata("d1", "u1").storedFileName());
        assertThrows(NotFoundException.class, () -> client.metadata("gone", "u1"));
        assertTrue(assertThrows(BadGatewayException.class, () -> client.metadata("empty", "u1")).getMessage().contains("no metadata"));
        assertTrue(assertThrows(BadGatewayException.class, () -> client.metadata("denied", "u1")).getMessage().contains("rejected"));
    }

    @Test
    void metadataOfAnUnreachableStoreIsABadGateway() {
        DmsClient down = new DmsClient(WebClient.builder().baseUrl("http://127.0.0.1:1").build(), 1_000, 1_000);

        assertTrue(assertThrows(BadGatewayException.class, () -> down.metadata("d1", "u1")).getMessage().contains("Unable to reach"));
    }

    @Test
    void downloadReturnsTheStoredBytesFromTheObjectKeyPath() {
        dms.respondBytes("/documents/cat/own/s.pdf", 200, "application/pdf", new byte[]{7, 8, 9});
        DmsDocument doc = new DmsDocument("d1", "cat", "own", "a.pdf", "s.pdf", "application/pdf", 3, null);

        assertArrayEquals(new byte[]{7, 8, 9}, client.download(doc, "u1"));
        assertEquals("u1", dms.requests().get(0).headers().get("x-user-id"));
    }

    @Test
    void downloadFailsWhenTheDocumentIsNotDescribedOrTheStoreFails() {
        assertThrows(BadGatewayException.class, () -> client.download(new DmsDocument("d", null, "o", "n", "s", "t", 1, null), "u"));
        assertThrows(BadGatewayException.class, () -> client.download(new DmsDocument("d", "c", null, "n", "s", "t", 1, null), "u"));
        assertThrows(BadGatewayException.class, () -> client.download(new DmsDocument("d", "c", "o", "n", null, "t", 1, null), "u"));

        dms.respond("/documents/cat/own/s.pdf", 404, "nope");
        DmsDocument doc = new DmsDocument("d1", "cat", "own", "a.pdf", "s.pdf", "application/pdf", 3, null);
        assertTrue(assertThrows(BadGatewayException.class, () -> client.download(doc, "u")).getMessage().contains("rejected"));

        dms.respondBytes("/documents/cat/own/s.pdf", 200, "application/pdf", new byte[0]);
        assertThrows(BadGatewayException.class, () -> client.download(doc, "u"));
    }

    @Test
    void downloadFromAnUnreachableStoreIsABadGateway() {
        DmsClient down = new DmsClient(WebClient.builder().baseUrl("http://127.0.0.1:1").build(), 1_000, 1_000);
        DmsDocument doc = new DmsDocument("d1", "cat", "own", "a.pdf", "s.pdf", "application/pdf", 3, null);

        assertTrue(assertThrows(BadGatewayException.class, () -> down.download(doc, "u")).getMessage().contains("Unable to reach"));
    }
}
