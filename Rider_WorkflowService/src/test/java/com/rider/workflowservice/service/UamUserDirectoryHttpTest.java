package com.rider.workflowservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.workflowservice.testsupport.StubHttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UamUserDirectory against a loopback stub of UAM: every answer shape UAM can give, including failures. */
class UamUserDirectoryHttpTest {

    private static final String API = "/api/v1/uam";
    private StubHttpServer uam;
    private UamUserDirectory directory;

    @BeforeEach
    void setUp() {
        uam = new StubHttpServer();
        directory = new UamUserDirectory(uam.url(), "http://unused/api/v1/uam", WebClient.builder(),
                "a-test-secret-of-at-least-32-characters-long", 500, 2000, 2000, "service-secret");
    }

    @AfterEach
    void tearDown() {
        uam.close();
    }

    @Test
    void lookupFindsAUserAndSendsABearerServiceToken() {
        uam.respond(API + "/users/u1", 200, "{\"success\":true,\"responseObject\":{\"id\":\"u1\"}}");

        assertEquals(UamUserDirectory.Lookup.FOUND, directory.lookup(" u1 "));

        String auth = uam.requests().get(0).headers().get("authorization");
        assertTrue(auth.startsWith("Bearer "), "a service token is sent, never anonymous");
    }

    @Test
    void lookupDistinguishesNotFoundBlankAndEmptyAnswers() {
        uam.respond(API + "/users/missing", 404, "{}");
        uam.respond(API + "/users/nobody", 200, "{\"success\":true}");
        uam.respond(API + "/users/failed", 200, "{\"success\":false,\"responseObject\":{\"id\":\"x\"}}");

        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookup("missing"));
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookup("nobody"));
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookup("failed"));
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookup(null));
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookup("  "));
        assertEquals(0, uam.countOf(API + "/users/ "), "blank ids never reach UAM");
    }

    @Test
    void lookupSaysUnavailableWhenUamFails() {
        uam.respond(API + "/users/boom", 500, "{}");

        assertEquals(UamUserDirectory.Lookup.UNAVAILABLE, directory.lookup("boom"));
    }

    @Test
    void contactOfBuildsNameEmailAndE164Phone() {
        uam.respond(API + "/users/u1", 200, "{\"success\":true,\"responseObject\":{\"id\":\"u1\",\"userName\":\"login\","
                + "\"displayName\":\"Asha Rao\",\"email\":\" asha@example.org \",\"phoneNumber\":{\"countryCode\":\"+91\",\"number\":\"9876543210\"}}}");
        uam.respond(API + "/users/u2", 200, "{\"success\":true,\"responseObject\":{\"id\":\"u2\",\"userName\":\"login2\","
                + "\"displayName\":\" \",\"email\":\"\"}}");

        UamUserDirectory.Contact asha = directory.contactOf("u1").orElseThrow();
        assertEquals("Asha Rao", asha.name());
        assertEquals("asha@example.org", asha.email());
        assertEquals("+919876543210", asha.phone());

        UamUserDirectory.Contact bare = directory.contactOf("u2").orElseThrow();
        assertEquals("login2", bare.name(), "falls back to the login name");
        assertNull(bare.email());
        assertNull(bare.phone());
    }

    @Test
    void contactOfIsEmptyWhenThereIsNothingToSend() {
        uam.respond(API + "/users/f", 200, "{\"success\":false}");
        uam.respond(API + "/users/e", 200, "{\"success\":true}");
        uam.respond(API + "/users/x", 500, "{}");

        assertTrue(directory.contactOf(null).isEmpty());
        assertTrue(directory.contactOf(" ").isEmpty());
        assertTrue(directory.contactOf("f").isEmpty());
        assertTrue(directory.contactOf("e").isEmpty());
        assertTrue(directory.contactOf("x").isEmpty());
    }

    @Test
    void userIdsWithRoleListsIdsAndDropsNulls() {
        uam.respond(API + "/users", 200, "{\"success\":true,\"responseObject\":{\"content\":[{\"id\":\"a\"},{\"userName\":\"noid\"},{\"id\":\"b\"}]}}");

        assertEquals(List.of("a", "b"), directory.userIdsWithRole(" REVIEWER "));

        assertTrue(uam.requests().get(0).query().contains("roleCode=REVIEWER"));
        assertTrue(uam.requests().get(0).query().contains("size=200"));
    }

    @Test
    void userIdsWithRoleIsEmptyForBlankRoleOrEmptyAnswers() {
        assertEquals(List.of(), directory.userIdsWithRole(null));
        assertEquals(List.of(), directory.userIdsWithRole(" "));
        assertEquals(0, uam.requests().size());

        uam.respond(API + "/users", 200, "{\"success\":true,\"responseObject\":{}}");
        assertEquals(List.of(), directory.userIdsWithRole("R"));
        uam.respond(API + "/users", 200, "{\"success\":true}");
        assertEquals(List.of(), directory.userIdsWithRole("R"));
        uam.respond(API + "/users", 200, "{\"success\":false}");
        assertEquals(List.of(), directory.userIdsWithRole("R"));
    }

    @Test
    void userIdsWithRoleFailsLoudlyWhenUamRejectsTheCall() {
        uam.respond(API + "/users", 403, "{}");

        assertThrows(DownstreamUnavailableException.class, () -> directory.userIdsWithRole("R"));
    }

    @Test
    void departmentMembersCarriesTheOrganizationAndTheServiceToken() {
        uam.respond(API + "/internal/org/departments/OPS/members", 200,
                "{\"success\":true,\"responseObject\":{\"found\":true,\"userIds\":[\"u1\",\"u2\"]}}");

        UamUserDirectory.DepartmentMembers members = directory.departmentMembers(" org-a ", " OPS ");

        assertTrue(members.found());
        assertEquals(List.of("u1", "u2"), members.userIds());
        StubHttpServer.Received request = uam.requests().get(0);
        assertEquals("service-secret", request.headers().get("x-rider-service-token"));
        assertTrue(request.query().contains("org-a"), "scoped to the organization");
    }

    @Test
    void departmentMembersHandlesUnknownDepartmentsAndBlankInput() {
        uam.respond(API + "/internal/org/departments/NONE/members", 200, "{\"success\":true,\"responseObject\":{\"found\":false}}");
        uam.respond(API + "/internal/org/departments/BAD/members", 200, "{\"success\":false}");

        assertEquals(false, directory.departmentMembers("org", "NONE").found());
        assertEquals(List.of(), directory.departmentMembers("org", "NONE").userIds());
        assertEquals(false, directory.departmentMembers("org", "BAD").found());
        assertEquals(false, directory.departmentMembers(null, "OPS").found());
        assertEquals(false, directory.departmentMembers(" ", "OPS").found());
        assertEquals(false, directory.departmentMembers("org", null).found());
        assertEquals(false, directory.departmentMembers("org", " ").found());
    }

    @Test
    void lookupDepartmentMapsFoundNotFoundAndFailure() {
        uam.respond(API + "/internal/org/departments/OPS/members", 200, "{\"success\":true,\"responseObject\":{\"found\":true}}");
        uam.respond(API + "/internal/org/departments/NONE/members", 200, "{\"success\":true,\"responseObject\":{\"found\":false}}");
        uam.respond(API + "/internal/org/departments/DOWN/members", 500, "{}");

        assertEquals(UamUserDirectory.Lookup.FOUND, directory.lookupDepartment("org", "OPS"));
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookupDepartment("org", "NONE"));
        assertEquals(UamUserDirectory.Lookup.UNAVAILABLE, directory.lookupDepartment("org", "DOWN"));
    }

    @Test
    void departmentCodesOfAreCachedPerOrganizationAndUser() {
        uam.respond(API + "/internal/org/users/u1/departments", 200, "{\"success\":true,\"responseObject\":[\"OPS\",\"ROOT\"]}");

        assertEquals(List.of("OPS", "ROOT"), directory.departmentCodesOf("org-a", "u1"));
        assertEquals(List.of("OPS", "ROOT"), directory.departmentCodesOf("org-a", "u1"));
        assertEquals(1, uam.countOf(API + "/internal/org/users/u1/departments"), "second call is served from the cache");

        directory.departmentCodesOf("org-b", "u1");
        assertEquals(2, uam.countOf(API + "/internal/org/users/u1/departments"), "another organization is a different cache entry");
    }

    @Test
    void departmentCodesOfIsEmptyForBlankInputAndUnsuccessfulAnswersButFailsOnErrors() {
        uam.respond(API + "/internal/org/users/n/departments", 200, "{\"success\":false}");
        uam.respond(API + "/internal/org/users/x/departments", 500, "{}");

        assertEquals(List.of(), directory.departmentCodesOf(null, "u"));
        assertEquals(List.of(), directory.departmentCodesOf("org", null));
        assertEquals(List.of(), directory.departmentCodesOf(" ", "u"));
        assertEquals(List.of(), directory.departmentCodesOf("org", " "));
        assertEquals(List.of(), directory.departmentCodesOf("org", "n"));
        assertThrows(DownstreamUnavailableException.class, () -> directory.departmentCodesOf("org", "x"));
    }

    @Test
    void lookupRoleDistinguishesFoundNotFoundAndFailure() {
        uam.respond(API + "/roles", 200, "{\"success\":true,\"responseObject\":{\"content\":[{\"code\":\"R\"}]}}");

        assertEquals(UamUserDirectory.Lookup.FOUND, directory.lookupRole(" R "));
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookupRole(null));
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookupRole("  "));

        uam.respond(API + "/roles", 200, "{\"success\":true,\"responseObject\":{\"content\":[]}}");
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookupRole("R"));
        uam.respond(API + "/roles", 200, "{\"success\":true,\"responseObject\":{}}");
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookupRole("R"));
        uam.respond(API + "/roles", 200, "{\"success\":true}");
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookupRole("R"));
        uam.respond(API + "/roles", 200, "{\"success\":false}");
        assertEquals(UamUserDirectory.Lookup.NOT_FOUND, directory.lookupRole("R"));
        uam.respond(API + "/roles", 500, "{}");
        assertEquals(UamUserDirectory.Lookup.UNAVAILABLE, directory.lookupRole("R"));
    }

    @Test
    void describeNamesTheStatusButNeverSecrets() {
        WebClientResponseException unauthorized = WebClientResponseException.create(401, "Unauthorized", null, null, null);
        WebClientResponseException serverError = WebClientResponseException.create(500, "Server Error", null, null, null);

        assertTrue(UamUserDirectory.describe(unauthorized).contains("HTTP 401"));
        assertTrue(UamUserDirectory.describe(unauthorized).contains("must equal UAM's"));
        assertEquals("HTTP 500", UamUserDirectory.describe(serverError));
        assertEquals("unknown", UamUserDirectory.describe(null));
        assertEquals("IllegalStateException: boom", UamUserDirectory.describe(new IllegalStateException("boom")));
    }

    @Test
    void toContactUsesTheLoginNameWhenThereIsNoDisplayName() {
        UamUserDirectory.Contact contact = UamUserDirectory.toContact(
                new UamUserDirectory.UserItem("id", "login", null, null, null));

        assertEquals("login", contact.name());
        assertNull(contact.email());
        assertNull(contact.phone());
    }

    @Test
    void e164MobileTreatsABlankNumberAsNone() {
        assertNull(UamUserDirectory.e164Mobile(new UamUserDirectory.Phone("+91", "  ")));
    }
}
