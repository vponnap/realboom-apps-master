package com.realboom.qa.api;

import com.realboom.qa.core.EndpointLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EndpointLogTest {

    @BeforeEach
    void reset() {
        EndpointLog.clear();
    }

    @Test
    void keepsOnlyThePathAndReplacesIds() {
        assertThat(EndpointLog.normalize("http://localhost:9101/api/v1/uam/users/3f2b8c1e-1111-4222-8333-444455556666?x=1"))
                .isEqualTo("/api/v1/uam/users/{id}");
        assertThat(EndpointLog.normalize("https://gw/api/v1/ride/rides/12345/cancel")).isEqualTo("/api/v1/ride/rides/{id}/cancel");
        assertThat(EndpointLog.normalize("/api/v1/dms/documents/507f1f77bcf86cd799439011")).isEqualTo("/api/v1/dms/documents/{id}");
        assertThat(EndpointLog.normalize("/api/v1/config/qa/runs")).isEqualTo("/api/v1/config/qa/runs");
    }

    @Test
    void ignoresAddressesWithoutAPath() {
        assertThat(EndpointLog.normalize(null)).isNull();
        assertThat(EndpointLog.normalize(" ")).isNull();
        assertThat(EndpointLog.normalize("http://localhost:9101")).isNull();
        assertThat(EndpointLog.normalize("http://bad host/x y")).isNull();
    }

    @Test
    void countsCallsAndStatusCodesPerEndpoint() {
        EndpointLog.record("get", "http://h/api/v1/uam/users/1", 200);
        EndpointLog.record("GET", "http://h/api/v1/uam/users/2", 404);
        EndpointLog.record("POST", "http://h/api/v1/uam/users", 201);
        assertThat(EndpointLog.toJson()).isEqualTo(
                "[{\"method\":\"GET\",\"path\":\"/api/v1/uam/users/{id}\",\"count\":2,\"status\":[200,404]},"
                        + "{\"method\":\"POST\",\"path\":\"/api/v1/uam/users\",\"count\":1,\"status\":[201]}]");
    }

    @Test
    void givesNothingWhenNoCallWasMadeAndForgetsOnClear() {
        assertThat(EndpointLog.toJson()).isNull();
        EndpointLog.record("GET", "/api/v1/a", 200);
        EndpointLog.clear();
        assertThat(EndpointLog.toJson()).isNull();
    }

    @Test
    void keepsAtMostOneHundredDifferentEndpoints() {
        for (int i = 0; i < EndpointLog.MAX_ENDPOINTS + 20; i++) {
            EndpointLog.record("GET", "/api/v1/x/p" + i, 200);
        }
        assertThat(EndpointLog.toJson().split("\"method\"", -1)).hasSize(EndpointLog.MAX_ENDPOINTS + 1);
        EndpointLog.record("GET", "/api/v1/x/p0", 200);   // an endpoint already kept still counts
        assertThat(EndpointLog.toJson()).contains("\"path\":\"/api/v1/x/p0\",\"count\":2");
    }
}
