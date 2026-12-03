package com.rider.admin.integration.ride;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import com.rider.admin.integration.resilience.ResilientCallers;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** RideService returns LocalDateTime as an array; Admin's ride list must read it instead of failing to parse "". */
class RideServiceClientDateTest {

    private static LocalDateTime date(String json, String field) throws Exception {
        JsonNode node = new ObjectMapper().readTree(json);
        RideServiceClient client = new RideServiceClient(mock(WebClient.class), mock(ResilientCallers.class),
                Clock.system(ZoneId.of("Asia/Kolkata")));
        return client.date(node, field);
    }

    @Test
    void readsArrayDates() throws Exception {
        assertThat(date("{\"createdAt\":[2026,10,10,22,11,13,92248422]}", "createdAt"))
                .isEqualTo(LocalDateTime.of(2026, 10, 10, 22, 11, 13, 92248422));
    }

    @Test
    void readsArrayDatesWithoutSecondsOrNanos() throws Exception {
        assertThat(date("{\"createdAt\":[2026,10,10,22,11]}", "createdAt"))
                .isEqualTo(LocalDateTime.of(2026, 10, 10, 22, 11));
    }

    @Test
    void readsIsoText() throws Exception {
        assertThat(date("{\"createdAt\":\"2026-10-10T22:11:13\"}", "createdAt"))
                .isEqualTo(LocalDateTime.of(2026, 10, 10, 22, 11, 13));
    }

    @Test
    void nullBlankOrMissingIsNull() throws Exception {
        assertThat(date("{\"createdAt\":null}", "createdAt")).isNull();
        assertThat(date("{\"createdAt\":\"\"}", "createdAt")).isNull();
        assertThat(date("{}", "createdAt")).isNull();
    }

    @Test
    void offsetAndZTextIsConvertedToTheLegacyWallClockInsteadOfFailing() throws Exception {
        assertThat(date("{\"createdAt\":\"2026-10-10T16:41:13Z\"}", "createdAt"))
                .isEqualTo(LocalDateTime.of(2026, 10, 10, 22, 11, 13));
        assertThat(date("{\"createdAt\":\"2026-10-10T22:11:13+05:30\"}", "createdAt"))
                .isEqualTo(LocalDateTime.of(2026, 10, 10, 22, 11, 13));
    }

    @Test
    void garbageIsNullInsteadOfAParseFailure() throws Exception {
        assertThat(date("{\"createdAt\":\"soon\"}", "createdAt")).isNull();
    }
}
