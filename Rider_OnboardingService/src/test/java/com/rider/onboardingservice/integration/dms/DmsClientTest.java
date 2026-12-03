package com.rider.onboardingservice.integration.dms;

import com.rider.onboardingservice.exception.BadGatewayException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.integration.dms.dto.DmsDocument;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The DMS client sends the caller identity, unwraps the envelope and turns every failure into a 502 (or 404 for unknown ids). */
class DmsClientTest {

    private static final String DOC_JSON = "{\"success\":true,\"responseObject\":{\"id\":\"d1\",\"category\":\"licence\","
            + "\"ownerId\":\"s1\",\"originalFileName\":\"a.pdf\",\"storedFileName\":\"x y.pdf\",\"contentType\":\"application/pdf\",\"sizeBytes\":3}}";

    private final List<ClientRequest> sent = new ArrayList<>();

    private DmsClient client(Function<ClientRequest, ClientResponse> answer) {
        WebClient webClient = WebClient.builder().baseUrl("http://dms.test").exchangeFunction(request -> {
            sent.add(request);
            return Mono.just(answer.apply(request));
        }).build();
        return new DmsClient(webClient);
    }

    private static ClientResponse json(HttpStatus status, String body) {
        return ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build();
    }

    private static final MockMultipartFile FILE = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[] {1, 2, 3});

    @Test
    void uploadSendsCallerIdentityAndReturnsTheStoredDocument() {
        DmsClient dms = client(r -> json(HttpStatus.OK, DOC_JSON));

        DmsDocument doc = dms.upload("licence", "s1", FILE, "s1", DmsClient.APPLICANT_ROLE);

        assertEquals("d1", doc.id());
        ClientRequest req = sent.get(0);
        assertEquals("/documents", req.url().getPath());
        assertEquals("s1", req.headers().getFirst("X-User-Id"));
        assertEquals("APPLICANT", req.headers().getFirst("X-User-Role"));
    }

    @Test
    void uploadSendsTheOrganizationHeaderWhenOneIsGiven() {
        DmsClient dms = client(r -> json(HttpStatus.OK, DOC_JSON));
        dms.upload("licence", "s1", FILE, "s1", DmsClient.APPLICANT_ROLE, " org-42 ");
        assertEquals("org-42", sent.get(0).headers().getFirst("X-Tenant-Id"));
    }

    @Test
    void uploadWithoutAnOrganizationOmitsTheHeader() {
        DmsClient dms = client(r -> json(HttpStatus.OK, DOC_JSON));
        dms.upload("licence", "s1", FILE, "s1", DmsClient.APPLICANT_ROLE);
        dms.upload("licence", "s1", FILE, "s1", DmsClient.APPLICANT_ROLE, " ");
        assertEquals(null, sent.get(0).headers().getFirst("X-Tenant-Id"));
        assertEquals(null, sent.get(1).headers().getFirst("X-Tenant-Id"));
    }

    @Test
    void uploadWithoutIdentityOmitsTheHeaders() {
        DmsClient dms = client(r -> json(HttpStatus.OK, DOC_JSON));
        dms.upload("licence", "s1", new MockMultipartFile("file", null, "application/pdf", new byte[] {1}), null, " ");
        assertEquals(null, sent.get(0).headers().getFirst("X-User-Id"));
        assertEquals(null, sent.get(0).headers().getFirst("X-User-Role"));
    }

    @Test
    void uploadRejectsAnEmptyFileAndAnEmptyEnvelope() {
        DmsClient dms = client(r -> json(HttpStatus.OK, "{\"success\":true}"));
        assertThrows(BadGatewayException.class, () -> dms.upload("c", "o", null, "o", "r"));
        assertThrows(BadGatewayException.class,
                () -> dms.upload("c", "o", new MockMultipartFile("file", new byte[0]), "o", "r"));
        BadGatewayException e = assertThrows(BadGatewayException.class, () -> dms.upload("c", "o", FILE, "o", "r"));
        assertTrue(e.getMessage().contains("empty response"));
    }

    @Test
    void uploadRefusedByDmsSurfacesItsMessageAndHintsAtTheGatewayTokenOn401() {
        DmsClient bad = client(r -> json(HttpStatus.BAD_REQUEST, "virus found"));
        BadGatewayException e = assertThrows(BadGatewayException.class, () -> bad.upload("c", "o", FILE, "o", "r"));
        assertTrue(e.getMessage().contains("virus found"));

        DmsClient unauthorised = client(r -> json(HttpStatus.UNAUTHORIZED, ""));
        e = assertThrows(BadGatewayException.class, () -> unauthorised.upload("c", "o", FILE, "o", "r"));
        assertTrue(e.getMessage().contains("HTTP 401") && e.getMessage().contains("GATEWAY_FORWARD_KEY"));
    }

    @Test
    void uploadWhenDmsIsUnreachableIsBadGateway() {
        WebClient broken = WebClient.builder().baseUrl("http://dms.test")
                .exchangeFunction(r -> Mono.error(new IllegalStateException("connection refused"))).build();
        BadGatewayException e = assertThrows(BadGatewayException.class,
                () -> new DmsClient(broken).upload("c", "o", FILE, "o", "r"));
        assertTrue(e.getMessage().contains("Unable to reach"));
    }

    @Test
    void metadataReturnsTheDocumentAndMapsNotFoundTo404ButOtherErrorsTo502() {
        DmsClient ok = client(r -> json(HttpStatus.OK, DOC_JSON));
        assertEquals("a.pdf", ok.metadata("d1", "s1", DmsClient.INTERNAL_ROLE).originalFileName());
        assertEquals("/documents/metadata/d1", sent.get(0).url().getPath());

        DmsClient missing = client(r -> json(HttpStatus.NOT_FOUND, "{}"));
        assertThrows(NotFoundException.class, () -> missing.metadata("x.jpg", "s1", "r"));

        DmsClient forbidden = client(r -> json(HttpStatus.FORBIDDEN, "no"));
        assertThrows(BadGatewayException.class, () -> forbidden.metadata("d", "s1", "r"));

        DmsClient empty = client(r -> json(HttpStatus.OK, "{}"));
        assertThrows(BadGatewayException.class, () -> empty.metadata("d", "s1", "r"));

        WebClient broken = WebClient.builder().baseUrl("http://dms.test")
                .exchangeFunction(r -> Mono.error(new IllegalStateException("down"))).build();
        assertThrows(BadGatewayException.class, () -> new DmsClient(broken).metadata("d", "s1", "r"));
    }

    @Test
    void downloadFetchesTheObjectKeyPathAndRejectsIncompleteDescriptions() {
        DmsClient ok = client(r -> ClientResponse.create(HttpStatus.OK).body("abc").build());
        DmsDocument doc = new DmsDocument("d1", "licence", "s1", "a.pdf", "x y.pdf", "application/pdf", 3, null);

        assertArrayEquals("abc".getBytes(), ok.download(doc, "s1", DmsClient.INTERNAL_ROLE));
        assertTrue(sent.get(0).url().getRawPath().startsWith("/documents/licence/s1/x"));

        assertThrows(BadGatewayException.class, () -> ok.download(
                new DmsDocument("d1", null, "s1", "a", "b", "t", 1, null), "s1", "r"));
        assertThrows(BadGatewayException.class, () -> ok.download(
                new DmsDocument("d1", "c", null, "a", "b", "t", 1, null), "s1", "r"));
        assertThrows(BadGatewayException.class, () -> ok.download(
                new DmsDocument("d1", "c", "o", "a", null, "t", 1, null), "s1", "r"));

        DmsClient rejected = client(r -> json(HttpStatus.FORBIDDEN, "no access"));
        assertThrows(BadGatewayException.class, () -> rejected.download(doc, "s1", "r"));

        DmsClient noBody = client(r -> ClientResponse.create(HttpStatus.OK).build());
        assertThrows(BadGatewayException.class, () -> noBody.download(doc, "s1", "r"));

        WebClient broken = WebClient.builder().baseUrl("http://dms.test")
                .exchangeFunction(r -> Mono.error(new IllegalStateException("down"))).build();
        assertThrows(BadGatewayException.class, () -> new DmsClient(broken).download(doc, "s1", "r"));
    }
    /** The multipart body the client actually wrote for a request, as text. */
    private static String bodyOf(ClientRequest request) {
        MockClientHttpRequest written = new MockClientHttpRequest(HttpMethod.POST, "/documents");
        request.body().insert(written, new BodyInserter.Context() {
            @Override
            public List<HttpMessageWriter<?>> messageWriters() {
                return ExchangeStrategies.withDefaults().messageWriters();
            }

            @Override
            public Optional<ServerHttpRequest> serverRequest() {
                return Optional.empty();
            }

            @Override
            public Map<String, Object> hints() {
                return Map.of();
            }
        }).block();
        return written.getBodyAsString().block();
    }

    /** The value of one named form part of a written multipart body, or null when the part is absent. */
    private static String partValue(String body, String name) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("name=\"" + name + "\"[^\r\n]*\r\n(?:[^\r\n]+\r\n)*\r\n([^\r\n]*)\r\n")
                .matcher(body);
        return m.find() ? m.group(1) : null;
    }

    @Test
    void uploadSendsTheDocumentTypeAsAPartNextToTheCategory() {
        DmsClient dms = client(r -> json(HttpStatus.OK, DOC_JSON));

        dms.upload("driver-documents", "s1", FILE, "s1", DmsClient.APPLICANT_ROLE, "org-42", " DRIVER_AADHAAR ");

        String body = bodyOf(sent.get(0));
        assertEquals("DRIVER_AADHAAR", partValue(body, "documentType"), body);
        assertEquals("driver-documents", partValue(body, "category"));
        assertEquals("s1", partValue(body, "ownerId"));
        assertTrue(body.contains("filename=\"a.pdf\""));
        assertEquals("org-42", sent.get(0).headers().getFirst("X-Tenant-Id"));
    }

    @Test
    void uploadWithoutADocumentTypeLeavesThePartOutForOldForms() {
        DmsClient dms = client(r -> json(HttpStatus.OK, DOC_JSON));

        dms.upload("aadhaar_card", "s1", FILE, "s1", DmsClient.APPLICANT_ROLE, "org-42");
        dms.upload("aadhaar_card", "s1", FILE, "s1", DmsClient.APPLICANT_ROLE, "org-42", " ");

        assertEquals(2, sent.size());
        for (ClientRequest request : sent) {
            String body = bodyOf(request);
            assertFalse(body.contains("documentType"), body);
            assertEquals("aadhaar_card", partValue(body, "category"));
        }
    }
}
