package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The HTTP surface of /api/v1/workflow/change-requests: request binding, status codes and the response envelope, with
 * real bearer tokens through the real auth filter. The owner callback is never reached here (nothing is approved).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ChangeRequestApiTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String BASE = "/api/v1/workflow/change-requests";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mvc;
    @Value("${jwt.secret}")
    private String secret;

    private String token(String user, String role, List<String> roles) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return "Bearer " + Jwts.builder().subject(user).claim("role", role).claim("roles", roles)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    private String maker() {
        return token("api-maker", "ADMIN", List.of("ADMIN"));
    }

    private String checker() {
        return token("api-checker", "CONFIG_CHECKER", List.of("CONFIG_CHECKER"));
    }

    private static String body(String subjectType, String before, String after) {
        return "{\"subjectType\":\"" + subjectType + "\",\"subjectId\":\"s1\",\"title\":\"Change fee\",\"summary\":\"why\","
                + "\"before\":" + before + ",\"after\":" + after + ",\"callbackUrl\":\"http://owner.test/apply\",\"comment\":\"pls\"}";
    }

    private MvcResult send(MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        MvcResult result = mvc.perform(request).andReturn();
        assertEquals(expectedStatus, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return result;
    }

    private JsonNode submit(String subjectType) throws Exception {
        MvcResult result = send(post(BASE).header("Authorization", maker()).contentType(MediaType.APPLICATION_JSON)
                .content(body(subjectType, "{\"fee\":1}", "{\"fee\":2}")), 201);
        return MAPPER.readTree(result.getResponse().getContentAsString()).get("object");
    }

    private static String type() {
        return "API_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    @Test
    void submitAnswers201WithTheDetailAndTheDiff() throws Exception {
        JsonNode detail = submit(type());

        assertEquals("PENDING", detail.get("request").get("status").asText());
        assertEquals("api-maker", detail.get("request").get("maker").asText());
        assertEquals(1, detail.get("diff").get("changed").asInt());
        assertEquals("fee", detail.get("diff").get("entries").get(0).get("path").asText());
        assertEquals("CHANGED", detail.get("diff").get("entries").get(0).get("change").asText());
        assertTrue(detail.get("request").path("callbackUrl").isMissingNode(), "the owner's address is not shown");
    }

    @Test
    void badBodiesAre400() throws Exception {
        String t = type();
        send(post(BASE).header("Authorization", maker()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"subjectType\":\"" + t + "\"}"), 400);
        send(post(BASE).header("Authorization", maker()).contentType(MediaType.APPLICATION_JSON)
                .content(body(t, "[1]", "{\"a\":1}")), 400);
        send(post(BASE).header("Authorization", maker()).contentType(MediaType.APPLICATION_JSON)
                .content(body(t, "{\"a\":1}", "{\"a\":1}")), 400);
        send(post(BASE).header("Authorization", maker()).contentType(MediaType.APPLICATION_JSON)
                .content(body(t, "{\"a\":1}", "{\"a\":2}").replace("http://owner.test/apply", "file:///etc/passwd")), 400);
        send(post(BASE).header("Authorization", maker()).contentType(MediaType.APPLICATION_JSON).content("not json"), 400);
    }

    @Test
    void noTokenIs401() throws Exception {
        send(get(BASE), 401);
    }

    @Test
    void rejectWithoutACommentIs400AndWithOneIs200() throws Exception {
        String id = submit(type()).get("request").get("id").asText();

        send(post(BASE + "/" + id + "/reject").header("Authorization", checker()).contentType(MediaType.APPLICATION_JSON).content("{}"), 400);
        send(post(BASE + "/" + id + "/reject").header("Authorization", checker()), 400);
        MvcResult result = send(post(BASE + "/" + id + "/reject").header("Authorization", checker())
                .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"too risky\"}"), 200);

        JsonNode request = MAPPER.readTree(result.getResponse().getContentAsString()).get("object").get("request");
        assertEquals("REJECTED", request.get("status").asText());
        assertEquals("too risky", request.get("checkerComment").asText());
    }

    @Test
    void theMakerApprovingTheirOwnRequestIs403AndAnOutsiderToo() throws Exception {
        String id = submit(type()).get("request").get("id").asText();

        MvcResult own = send(post(BASE + "/" + id + "/approve").header("Authorization", maker()), 403);
        assertTrue(own.getResponse().getContentAsString().contains("You made this request, so someone else must review it."));
        send(post(BASE + "/" + id + "/approve").header("Authorization", token("api-outsider", "ADMIN", List.of("ADMIN"))), 403);
        send(post(BASE + "/" + id + "/withdraw").header("Authorization", checker()), 403);
    }

    @Test
    void anUnknownRequestIs404AndADecidedOneIs409() throws Exception {
        send(get(BASE + "/no-such-id").header("Authorization", maker()), 404);
        send(get(BASE + "/no-such-id/timeline").header("Authorization", maker()), 404);

        String id = submit(type()).get("request").get("id").asText();
        send(post(BASE + "/" + id + "/withdraw").header("Authorization", maker()), 200);
        send(post(BASE + "/" + id + "/withdraw").header("Authorization", maker()), 409);
        send(post(BASE + "/" + id + "/approve").header("Authorization", checker()), 409);
    }

    @Test
    void listCarriesTheTotalInAHeaderAndTheFiltersWork() throws Exception {
        String t = type();
        submit(t);
        submit(t);

        MvcResult all = send(get(BASE).header("Authorization", maker()).param("subjectType", t).param("size", "1"), 200);
        assertEquals("2", all.getResponse().getHeader("X-Total-Count"));
        JsonNode page = MAPPER.readTree(all.getResponse().getContentAsString()).get("object");
        assertEquals(1, page.get("items").size());
        assertEquals(2, page.get("total").asInt());

        MvcResult mine = send(get(BASE).header("Authorization", maker()).param("subjectType", t).param("mine", "true"), 200);
        assertEquals("2", mine.getResponse().getHeader("X-Total-Count"));
        MvcResult notMine = send(get(BASE).header("Authorization", checker()).param("subjectType", t).param("mine", "true"), 200);
        assertEquals("0", notMine.getResponse().getHeader("X-Total-Count"));
        MvcResult review = send(get(BASE).header("Authorization", checker()).param("subjectType", t).param("pendingForMe", "true"), 200);
        assertEquals("2", review.getResponse().getHeader("X-Total-Count"));
        send(get(BASE).header("Authorization", maker()).param("status", "bogus"), 400);
    }

    @Test
    void theTimelineEndpointReturnsTheReviewHistory() throws Exception {
        String id = submit(type()).get("request").get("id").asText();
        MvcResult result = send(get(BASE + "/" + id + "/timeline").header("Authorization", maker()), 200);
        JsonNode timeline = MAPPER.readTree(result.getResponse().getContentAsString()).get("object");
        assertEquals("change-approval", timeline.get("processKey").asText());
        assertEquals("STARTED", timeline.get("entries").get(0).get("type").asText());
        assertEquals("api-maker", timeline.get("entries").get(0).get("actor").asText());
    }
}
