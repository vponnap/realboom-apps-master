package com.railcab.wallet.adapter.out.uam;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.DirectoryUser;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UamUserDirectoryClientTest {

    private static final String SECRET = "0123456789012345678901234567890123456789";
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final List<URI> calls = new ArrayList<>();
    private final List<HttpHeaders> headers = new ArrayList<>();

    private UamUserDirectoryClient client(Function<URI, ClientResponse> responder) {
        WebClient web = WebClient.builder().baseUrl("http://uam").exchangeFunction(req -> {
            calls.add(req.url());
            headers.add(req.headers());
            return Mono.just(responder.apply(req.url()));
        }).build();
        return new UamUserDirectoryClient(web, caller(), SECRET, "svc-token", new ObjectMapper(), clock);
    }

    private static ResilientCaller caller() {
        return new ResilientCaller("uam-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(5)).withMaxAttempts(1));
    }

    private static ClientResponse ok(String body) {
        return ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(body).build();
    }

    private static ClientResponse status(HttpStatus s) {
        return ClientResponse.create(s).body("{}").build();
    }

    private static String wrap(String obj) {
        return "{\"responseObject\":" + obj + "}";
    }

    @Test
    void existsMatchesIdAndSendsSignedTokens() {
        UamUserDirectoryClient c = client(u -> ok(wrap("[{\"id\":\"u1\"},{\"id\":\"u2\"}]")));
        assertTrue(c.exists("u2"));
        assertFalse(c.exists("zz"));
        assertTrue(headers.get(0).get("Authorization").get(0).startsWith("Bearer "));
        assertEquals("svc-token", headers.get(0).get("X-Rider-Service-Token").get(0));
    }

    @Test
    void existsIsFalseForEmptyOrNonArrayBody() {
        assertFalse(client(u -> ok("")).exists("u1"));
        assertFalse(client(u -> ok(wrap("{\"id\":\"u1\"}"))).exists("u1"));
    }

    @Test
    void unconfiguredDirectoryAnswersDownstreamUnavailable() {
        UamUserDirectoryClient c = new UamUserDirectoryClient(null, caller(), SECRET, "t", new ObjectMapper(), clock);
        WalletDomainException e = assertThrows(WalletDomainException.class, () -> c.exists("u1"));
        assertEquals(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, e.errorCode());
    }

    @Test
    void rejectedAndUnreadableAnswersAreNeverNotFound() {
        for (UamUserDirectoryClient c : new UamUserDirectoryClient[]{
                client(u -> status(HttpStatus.UNAUTHORIZED)), client(u -> ok("not json {")),
                client(u -> status(HttpStatus.INTERNAL_SERVER_ERROR))}) {
            WalletDomainException e = assertThrows(WalletDomainException.class, () -> c.exists("u1"));
            assertEquals(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, e.errorCode());
        }
    }

    @Test
    void teamTreeSkipsNodesWithoutUserIdAndBlankTenantShortCircuits() {
        UamUserDirectoryClient c = client(u -> ok(wrap(
                "[{\"userId\":\"a\",\"fullName\":\"A\",\"managerUserId\":\"m\"},{\"fullName\":\"x\"}]")));
        assertTrue(c.teamTree(null, "m").isEmpty());
        assertTrue(c.teamTree(" ", "m").isEmpty());
        assertTrue(calls.isEmpty());
        var tree = c.teamTree("t1", "m");
        assertEquals(1, tree.size());
        assertEquals("a", tree.get(0).userId());
        assertTrue(calls.get(0).toString().contains("tenantId=t1"));
        assertTrue(client(u -> ok(wrap("{}"))).teamTree("t1", "m").isEmpty());
    }

    @Test
    void directReportsFilterAndTenantGuard() {
        UamUserDirectoryClient c = client(u -> ok(wrap("[{\"userId\":\"a\",\"fullName\":\"A\"},{\"userId\":\" \"}]")));
        assertTrue(c.directReports("", "m").isEmpty());
        assertEquals(1, c.directReports("t1", "m").size());
        assertTrue(client(u -> ok(wrap("null"))).directReports("t1", "m").isEmpty());
    }

    @Test
    void departmentHeadsKeepOnlyUnitsWithAHead() {
        UamUserDirectoryClient c = client(u -> ok(wrap("[{\"unitId\":\"1\",\"unitCode\":\"C\",\"unitName\":\"N\","
                + "\"headUserId\":\"h\",\"headName\":\"H\"},{\"unitId\":\"2\"}]")));
        assertTrue(c.departmentHeads(null).isEmpty());
        var heads = c.departmentHeads("t1");
        assertEquals(1, heads.size());
        assertEquals("h", heads.get(0).userId());
        assertTrue(client(u -> ok(wrap("{}"))).departmentHeads("t1").isEmpty());
    }

    @Test
    void applicationsSkipInactiveAndFallBackToCodeAsName() {
        String items = "[{\"code\":\"A\",\"name\":\"App A\"},{\"code\":\"B\",\"active\":false},"
                + "{\"code\":\"C\",\"active\":true},{\"name\":\"x\"}]";
        for (String body : new String[]{wrap(items), wrap("{\"content\":" + items + "}")}) {
            var apps = client(u -> ok(body)).applications("t1");
            assertEquals(2, apps.size());
            assertEquals("A", apps.get(0).code());
            assertEquals("C", apps.get(1).name());
        }
    }

    @Test
    void applicationsCarryTheCallersOrganizationInTheServiceToken() {
        client(u -> ok(wrap("[]"))).applications("org-7");
        client(u -> ok(wrap("[]"))).applications(null);
        assertEquals(2, headers.size());
        String withOrganization = tokenPayload(headers.get(0));
        assertTrue(withOrganization.contains("\"tenantId\":\"org-7\""), withOrganization);
        assertTrue(withOrganization.contains("\"sub\":\"wallet-service\""), withOrganization);
        assertTrue(!tokenPayload(headers.get(1)).contains("tenantId"), "no organization given, none in the token");
    }

    private static String tokenPayload(HttpHeaders sent) {
        String token = sent.get("Authorization").get(0).substring("Bearer ".length());
        return new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    void notInOrganizationReturnsOnlyOutsiders() {
        UamUserDirectoryClient c = client(u -> ok(wrap("[\"u1\"]")));
        assertTrue(c.notInOrganization("t1", null).isEmpty());
        assertTrue(c.notInOrganization("t1", Arrays.asList(null, null)).isEmpty());
        assertEquals(Set.of("u1"), c.notInOrganization(null, List.of("u1")));
        assertTrue(calls.isEmpty());
        assertEquals(Set.of("u2"), c.notInOrganization("t1", List.of("u1", "u2")));
        assertEquals(Set.of("u1"), client(u -> ok(wrap("{}"))).notInOrganization("t1", List.of("u1")));
    }

    @Test
    void namesPreferDisplayNameThenUserName() {
        UamUserDirectoryClient c = client(u -> ok(wrap("[{\"id\":\"1\",\"displayName\":\"D\",\"userName\":\"un\"},"
                + "{\"id\":\"2\",\"userName\":\"u2\"},{\"id\":\"3\"},{\"displayName\":\"n\"}]")));
        assertTrue(c.names(null).isEmpty());
        assertTrue(c.names(List.of()).isEmpty());
        assertEquals(Map.of("1", "D", "2", "u2"), c.names(Arrays.asList("1", null, "2", "1", "3")));
        assertTrue(client(u -> ok(wrap("{}"))).names(List.of("1")).isEmpty());
    }

    @Test
    void lookupByEmailIsExactCaseInsensitiveAndMasked() {
        String user = "{\"id\":\"u1\",\"userName\":\"un\",\"email\":\"Asha@Example.com\","
                + "\"phoneNumber\":{\"number\":\"+91 98765 43210\"}}";
        UamUserDirectoryClient c = client(u -> {
            if (u.getPath().contains("effective")) {
                return ok(wrap("{\"applicationCodes\":[\"WALLET\",\"TRAIN\"]}"));
            }
            return ok(wrap("{\"content\":[" + user
                    + ",{\"id\":\"u2\",\"email\":\"asha@example.com.au\"},{\"id\":\"u3\"}]}"));
        });
        List<DirectoryUser> found = c.lookup("asha@example.com", 5);
        assertEquals(1, found.size());
        DirectoryUser d = found.get(0);
        assertEquals("u1", d.userId());
        assertEquals("un", d.displayName());
        assertEquals("********3210", d.maskedPhone());
        assertEquals("A***@Example.com", d.maskedEmail());
        assertEquals(List.of("WALLET", "TRAIN"), d.apps());
    }

    @Test
    void lookupByPhoneStripsSeparatorsAndHandlesMiss() {
        UamUserDirectoryClient hit = client(u -> {
            if (u.getPath().contains("effective")) {
                return ok(wrap("{}"));
            }
            return ok(wrap("{\"id\":\"u1\",\"displayName\":\"Asha\"}"));
        });
        List<DirectoryUser> found = hit.lookup("98 765-43210", 5);
        assertEquals(1, found.size());
        assertTrue(calls.get(0).getPath().endsWith("/by-phone/9876543210"));
        assertTrue(found.get(0).apps().isEmpty());
        assertEquals("Asha", found.get(0).displayName());
        assertTrue(client(u -> ok(wrap("null"))).lookup("123", 5).isEmpty());
        assertTrue(client(u -> ok(wrap("{\"displayName\":\"no id\"}"))).lookup("123", 5).isEmpty());
        assertEquals(0, client(u -> ok(wrap("{\"id\":\"u1\"}"))).lookup("123", 0).size());
    }
}
