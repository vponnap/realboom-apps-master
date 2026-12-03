package com.railcab.config.workspace;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.configtest.support.ConfigIntegrationTest;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Whole-application HTTP tests of the workspace API on the JPA adapter (H2 in PostgreSQL mode, real JWTs): the envelope,
 * validation, caller and organization taken from the token, privacy of personal items, and organization separation.
 */
class WorkspaceApiTest extends ConfigIntegrationTest {

    private static final String ITEMS = "/api/v1/config/workspace/items";
    private static final String SUMMARY = "/api/v1/config/workspace/summary";

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_workspace_item");
    }

    private static String token(String userId, String tenantId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        var builder = Jwts.builder().subject(userId).claim("role", "USER").expiration(new Date(System.currentTimeMillis() + 60_000));
        if (tenantId != null) {
            builder.claim("tenantId", tenantId);
        }
        return builder.signWith(key).compact();
    }

    private Reply as(String userId, String tenantId, String method, String path, String body) {
        return call(method, path, Map.of("Authorization", "Bearer " + token(userId, tenantId)), body);
    }

    private String createdId(String userId, String tenantId, String body) {
        Reply r = as(userId, tenantId, "POST", ITEMS, body);
        assertThat(r.status()).isEqualTo(201);
        return r.object().get("id").asText();
    }

    @Test
    void requiresAToken() {
        assertThat(anonymous("GET", ITEMS).status()).isEqualTo(401);
        assertThat(call("POST", ITEMS, Map.of(), "{}").status()).isEqualTo(401);
        assertThat(anonymous("GET", SUMMARY).status()).isEqualTo(401);
    }

    @Test
    void aSessionWithoutAnOrganizationHasNoWorkspace() {
        assertThat(as("alice", null, "GET", ITEMS, null).status()).isEqualTo(403);
        assertThat(as("alice", null, "POST", ITEMS, "{\"kind\":\"NOTE\",\"title\":\"t\"}").status()).isEqualTo(403);
    }

    @Test
    void creatingReturnsTheItemWithOwnerAndOrganizationFromTheTokenNotTheBody() {
        Reply r = as("alice", "org-a", "POST", ITEMS,
                "{\"kind\":\"TODO\",\"title\":\"call vendor\",\"ownerId\":\"evil\",\"tenantId\":\"org-z\",\"priority\":\"HIGH\",\"dueAt\":\"2026-10-25T10:00:00Z\"}");

        assertThat(r.status()).isEqualTo(201);
        JsonNode o = r.object();
        assertThat(o.get("ownerId").asText()).isEqualTo("alice");
        assertThat(o.get("visibility").asText()).isEqualTo("PRIVATE");
        assertThat(o.get("status").asText()).isEqualTo("OPEN");
        assertThat(o.get("priority").asText()).isEqualTo("HIGH");
        assertThat(jdbc.queryForObject("select tenant_id from config_workspace_item", String.class)).isEqualTo("org-a");
    }

    @Test
    void anInvalidItemIsRefusedWithFieldErrors() {
        Reply r = as("alice", "org-a", "POST", ITEMS, "{\"kind\":\"TODO\",\"title\":\"  \"}");

        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("errorCode").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(r.body().get("responseObject").get(0).get("field").asText()).isEqualTo("title");
        assertThat(as("alice", "org-a", "POST", ITEMS, "{\"title\":\"no kind\"}").status()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select count(*) from config_workspace_item", Integer.class)).isZero();
    }

    @Test
    void aPersonalNoteIsInvisibleToColleaguesAndToOtherOrganizations() {
        String id = createdId("alice", "org-a", "{\"kind\":\"NOTE\",\"title\":\"private\"}");

        assertThat(as("alice", "org-a", "GET", ITEMS + "/" + id, null).status()).isEqualTo(200);
        assertThat(as("bob", "org-a", "GET", ITEMS + "/" + id, null).status()).isEqualTo(404);
        assertThat(as("alice", "org-b", "GET", ITEMS + "/" + id, null).status()).isEqualTo(404);
        assertThat(as("bob", "org-a", "GET", ITEMS, null).object().get("totalElements").asInt()).isZero();
    }

    @Test
    void sharedItemsStayInsideTheirOrganization() {
        String id = createdId("alice", "org-a", "{\"kind\":\"HANDOVER\",\"body\":\"two reports failed\"}");

        assertThat(as("bob", "org-a", "GET", ITEMS, null).object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(as("zed", "org-b", "GET", ITEMS, null).object().get("totalElements").asInt()).isZero();
        assertThat(as("zed", "org-b", "DELETE", ITEMS + "/" + id, null).status()).isEqualTo(404);
        assertThat(as("zed", "org-b", "PUT", ITEMS + "/" + id, "{\"body\":\"hijack\"}").status()).isEqualTo(404);
        assertThat(jdbc.queryForObject("select body from config_workspace_item", String.class)).isEqualTo("two reports failed");
    }

    @Test
    void onlyTheOwnerEditsOrDeletesButTheAssigneeTicksOff() {
        String id = createdId("alice", "org-a", "{\"kind\":\"TASK\",\"title\":\"reconcile\",\"assigneeId\":\"bob\"}");

        assertThat(as("bob", "org-a", "PUT", ITEMS + "/" + id, "{\"title\":\"x\"}").status()).isEqualTo(403);
        assertThat(as("bob", "org-a", "DELETE", ITEMS + "/" + id, null).status()).isEqualTo(403);
        Reply done = as("bob", "org-a", "PUT", ITEMS + "/" + id + "/status", "{\"status\":\"DONE\"}");
        assertThat(done.status()).isEqualTo(200);
        assertThat(done.object().get("status").asText()).isEqualTo("DONE");
        assertThat(as("carol", "org-a", "PUT", ITEMS + "/" + id + "/status", "{\"status\":\"OPEN\"}").status()).isEqualTo(403);
        assertThat(as("alice", "org-a", "PUT", ITEMS + "/" + id, "{\"title\":\"renamed\"}").object().get("title").asText()).isEqualTo("renamed");
        assertThat(as("alice", "org-a", "DELETE", ITEMS + "/" + id, null).status()).isEqualTo(200);
        assertThat(as("alice", "org-a", "GET", ITEMS + "/" + id, null).status()).isEqualTo(404);
    }

    @Test
    void notesOnARecordAreListedByTheRecord() {
        createdId("alice", "org-a", "{\"kind\":\"RECORD_NOTE\",\"body\":\"called\",\"refType\":\"MATRIMONY_PROFILE\",\"refId\":\"p1\"}");
        createdId("alice", "org-a", "{\"kind\":\"RECORD_NOTE\",\"body\":\"other\",\"refType\":\"MATRIMONY_PROFILE\",\"refId\":\"p2\"}");

        Reply r = as("bob", "org-a", "GET", ITEMS + "?kind=RECORD_NOTE&refType=MATRIMONY_PROFILE&refId=p1", null);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(r.object().get("content").get(0).get("body").asText()).isEqualTo("called");
    }

    @Test
    void theHighPriorityOpenItemsCanBeListedOnTheirOwn() {
        createdId("alice", "org-a", "{\"kind\":\"TODO\",\"title\":\"urgent\",\"priority\":\"HIGH\"}");
        createdId("alice", "org-a", "{\"kind\":\"TODO\",\"title\":\"routine\"}");

        Reply r = as("alice", "org-a", "GET", ITEMS + "?kind=TODO&kind=TASK&status=OPEN&priority=HIGH&scope=INVOLVED", null);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(r.object().get("content").get(0).get("title").asText()).isEqualTo("urgent");
        assertThat(as("zed", "org-b", "GET", ITEMS + "?priority=HIGH", null).object().get("totalElements").asInt()).isZero();
    }

    @Test
    void theListIsPagedAndCapped() {
        for (int i = 0; i < 3; i++) {
            createdId("alice", "org-a", "{\"kind\":\"NOTE\",\"title\":\"n" + i + "\"}");
        }

        Reply r = as("alice", "org-a", "GET", ITEMS + "?size=2&page=1", null);

        assertThat(r.object().get("totalElements").asInt()).isEqualTo(3);
        assertThat(r.object().get("content").size()).isEqualTo(1);
        assertThat(as("alice", "org-a", "GET", ITEMS + "?size=1000", null).object().get("size").asInt()).isEqualTo(50);
    }

    @Test
    void theSummaryCountsTheCallersOwnWork() {
        createdId("alice", "org-a", "{\"kind\":\"TODO\",\"title\":\"a\"}");
        createdId("alice", "org-a", "{\"kind\":\"TODO\",\"title\":\"b\",\"dueAt\":\"2020-01-01T00:00:00Z\"}");
        createdId("bob", "org-a", "{\"kind\":\"TASK\",\"title\":\"c\",\"assigneeId\":\"alice\"}");

        JsonNode s = as("alice", "org-a", "GET", SUMMARY, null).object();

        assertThat(s.get("openTodos").asInt()).isEqualTo(2);
        assertThat(s.get("openAssigned").asInt()).isEqualTo(1);
        assertThat(s.get("overdue").asInt()).isEqualTo(1);
        assertThat(as("zed", "org-b", "GET", SUMMARY, null).object().get("openTodos").asInt()).isZero();
    }
}
