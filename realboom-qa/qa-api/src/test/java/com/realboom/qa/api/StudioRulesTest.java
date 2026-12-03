package com.realboom.qa.api;

import com.realboom.qa.core.StudioAssertions;
import com.realboom.qa.core.StudioRequest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudioRulesTest {

    private static StudioRequest request(String json) {
        return StudioRequest.parse(json).validate();
    }

    @Test
    void acceptsAnOrdinaryRequest() {
        StudioRequest r = request("{\"method\":\"post\",\"path\":\"/api/v1/uam/users\",\"query\":{\"a\":\"1\"},"
                + "\"headers\":{\"X-Trace\":\"t\"},\"body\":\"{\\\"name\\\":\\\"x\\\"}\"}");
        assertThat(r.method()).isEqualTo("POST");
        assertThat(r.query()).containsEntry("a", "1");
        assertThat(r.body()).isEqualTo("{\"name\":\"x\"}");
    }

    @Test
    void refusesPathsThatCouldReachAnotherHostOrFolder() {
        for (String path : new String[] {"http://evil/api/v1/x", "//evil/api/v1", "/other/v1", "/api/../etc", "/api/v1/x?y=1", "/api/v1/ x", ""}) {
            assertThatThrownBy(() -> request("{\"method\":\"GET\",\"path\":\"" + path + "\"}")).as(path).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void refusesUnknownMethodsAndABodyOnAGet() {
        assertThatThrownBy(() -> request("{\"method\":\"TRACE\",\"path\":\"/api/v1/x\"}")).hasMessageContaining("method");
        assertThatThrownBy(() -> request("{\"method\":\"GET\",\"path\":\"/api/v1/x\",\"body\":\"{}\"}")).hasMessageContaining("no body");
        assertThatThrownBy(() -> request("{\"method\":\"POST\",\"path\":\"/api/v1/x\",\"body\":\"not json\"}")).hasMessageContaining("valid JSON");
    }

    @Test
    void refusesHeadersThatCarryIdentityAndValuesThatLookLikeSecrets() {
        for (String header : new String[] {"Authorization", "authorization", "Cookie", "Host", "X-Forwarded-For", "Content-Length"}) {
            assertThatThrownBy(() -> request("{\"method\":\"GET\",\"path\":\"/api/v1/x\",\"headers\":{\"" + header + "\":\"v\"}}")).as(header).hasMessageContaining("not allowed");
        }
        assertThatThrownBy(() -> request("{\"method\":\"GET\",\"path\":\"/api/v1/x\",\"headers\":{\"X-A\":\"Bearer abc.def\"}}")).hasMessageContaining("secret");
        assertThatThrownBy(() -> request("{\"method\":\"GET\",\"path\":\"/api/v1/x\",\"query\":{\"t\":\"eyJhbGciOi.eyJzdWIiOi.sig\"}}")).hasMessageContaining("secret");
        assertThatThrownBy(() -> request("{\"method\":\"POST\",\"path\":\"/api/v1/x\",\"body\":\"{\\\"password\\\":\\\"p\\\"}\"}")).hasMessageContaining("secret");
    }

    @Test
    void refusesTooManyAndTooBig() {
        StringBuilder many = new StringBuilder("{\"method\":\"GET\",\"path\":\"/api/v1/x\",\"query\":{");
        for (int i = 0; i <= StudioRequest.MAX_QUERY; i++) {
            many.append(i == 0 ? "" : ",").append("\"q").append(i).append("\":\"v\"");
        }
        assertThatThrownBy(() -> request(many.append("}}").toString())).hasMessageContaining("query");
        String big = "\\\"" + "a".repeat(StudioRequest.MAX_BODY_BYTES) + "\\\"";
        assertThatThrownBy(() -> request("{\"method\":\"POST\",\"path\":\"/api/v1/x\",\"body\":\"" + big + "\"}")).hasMessageContaining("larger");
        assertThatThrownBy(() -> StudioRequest.parse("[1]")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StudioRequest.parse("{")).isInstanceOf(IllegalArgumentException.class);
    }

    private static final String BODY = "{\"responseObject\":{\"id\":\"u1\",\"name\":\"Asha Rao\",\"roles\":[{\"code\":\"ADMIN\"}]}}";
    private static final Map<String, String> HEADERS = Map.of("Content-Type", "application/json;charset=UTF-8");

    @Test
    void passesWhenEveryAssertionHolds() {
        String assertions = "[{\"type\":\"STATUS\",\"expected\":[200,201]},{\"type\":\"JSON_PATH_EXISTS\",\"path\":\"$.responseObject.id\"},"
                + "{\"type\":\"JSON_PATH_EQUALS\",\"path\":\"$.responseObject.id\",\"expected\":\"u1\"},"
                + "{\"type\":\"JSON_PATH_CONTAINS\",\"path\":\"$.responseObject.name\",\"expected\":\"Rao\"},"
                + "{\"type\":\"JSON_PATH_EQUALS\",\"path\":\"$.responseObject.roles[0].code\",\"expected\":\"ADMIN\"},"
                + "{\"type\":\"HEADER_CONTAINS\",\"name\":\"content-type\",\"expected\":\"JSON\"},{\"type\":\"MAX_TIME_MS\",\"expected\":2000}]";
        assertThat(StudioAssertions.check(assertions, 200, BODY, HEADERS, 150)).isEmpty();
    }

    @Test
    void reportsAllTheFailuresTogether() {
        String assertions = "[{\"type\":\"STATUS\",\"expected\":[204]},{\"type\":\"JSON_PATH_EXISTS\",\"path\":\"$.responseObject.missing\"},"
                + "{\"type\":\"JSON_PATH_EQUALS\",\"path\":\"$.responseObject.id\",\"expected\":\"zzz\"},"
                + "{\"type\":\"HEADER_CONTAINS\",\"name\":\"x-none\",\"expected\":\"a\"},{\"type\":\"MAX_TIME_MS\",\"expected\":100}]";
        assertThat(StudioAssertions.check(assertions, 200, BODY, HEADERS, 150))
                .hasSize(5)
                .anyMatch(f -> f.contains("expected HTTP status [204] but was 200"))
                .anyMatch(f -> f.contains("missing"))
                .anyMatch(f -> f.contains("zzz"))
                .anyMatch(f -> f.contains("x-none"))
                .anyMatch(f -> f.contains("150 ms"));
    }

    @Test
    void aBodyThatIsNotJsonFailsTheJsonChecksInsteadOfCrashing() {
        assertThat(StudioAssertions.check("[{\"type\":\"STATUS\",\"expected\":[502]},{\"type\":\"JSON_PATH_EXISTS\",\"path\":\"$.a\"}]", 502, "<html>bad gateway</html>", HEADERS, 5))
                .singleElement().asString().contains("not JSON");
    }

    @Test
    void refusesMalformedAssertions() {
        assertThatThrownBy(() -> StudioAssertions.check("not json", 200, BODY, HEADERS, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StudioAssertions.check("[]", 200, BODY, HEADERS, 1)).hasMessageContaining("1 to");
        assertThatThrownBy(() -> StudioAssertions.check("[{\"type\":\"JSON_PATH_EXISTS\",\"path\":\"$.a\"}]", 200, BODY, HEADERS, 1)).hasMessageContaining("STATUS");
        assertThatThrownBy(() -> StudioAssertions.check("[{\"type\":\"EVAL\",\"expected\":\"x\"}]", 200, BODY, HEADERS, 1)).hasMessageContaining("unknown assertion");
        assertThatThrownBy(() -> StudioAssertions.check("[{\"type\":\"STATUS\",\"expected\":[]}]", 200, BODY, HEADERS, 1)).hasMessageContaining("STATUS");
        assertThatThrownBy(() -> StudioAssertions.check("[{\"type\":\"STATUS\",\"expected\":[200]},{\"type\":\"JSON_PATH_EXISTS\",\"path\":\"a.b\"}]", 200, BODY, HEADERS, 1)).hasMessageContaining("$.");
        assertThatThrownBy(() -> StudioAssertions.check("[{\"type\":\"STATUS\",\"expected\":[200]},{\"type\":\"MAX_TIME_MS\",\"expected\":0}]", 200, BODY, HEADERS, 1)).hasMessageContaining("MAX_TIME_MS");
    }
}
