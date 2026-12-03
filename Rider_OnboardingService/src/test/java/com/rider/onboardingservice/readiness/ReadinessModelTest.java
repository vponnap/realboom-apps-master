package com.rider.onboardingservice.readiness;

import com.rider.onboardingservice.readiness.application.ReadinessCheckRunner;
import com.rider.onboardingservice.readiness.config.ReadinessProperties;
import com.rider.onboardingservice.readiness.domain.ReadinessCheck;
import com.rider.onboardingservice.readiness.domain.ReadinessReport;
import com.rider.onboardingservice.readiness.domain.ReadinessStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The readiness value types, the runner's isolation rules and the time-budget property. */
class ReadinessModelTest {

    @Test
    void messageKeyEndsWithTheStatusAndFixPathIsKeptOnlyWhenThereIsSomethingToFix() {
        assertEquals("k.pass", ReadinessCheck.of("X", "k", ReadinessStatus.PASS, null, "/fix").messageKey());
        assertNull(ReadinessCheck.of("X", "k", ReadinessStatus.PASS, null, "/fix").fixPath());
        assertNull(ReadinessCheck.of("X", "k", ReadinessStatus.NOT_APPLICABLE, null, "/fix").fixPath());
        assertEquals("k.not_applicable", ReadinessCheck.of("X", "k", ReadinessStatus.NOT_APPLICABLE, null, "/fix").messageKey());
        assertEquals("/fix", ReadinessCheck.of("X", "k", ReadinessStatus.FAIL, null, "/fix").fixPath());
        assertEquals("/fix", ReadinessCheck.of("X", "k", ReadinessStatus.WARN, null, "/fix").fixPath());
        assertEquals("/fix", ReadinessCheck.of("X", "k", ReadinessStatus.UNKNOWN, null, "/fix").fixPath());
        assertEquals(Map.of(), ReadinessCheck.of("X", "k", ReadinessStatus.PASS, null, null).params());
    }

    @Test
    void paramsAreCopiedAndMayNotHoldNulls() {
        Map<String, String> params = new HashMap<>();
        params.put("a", "1");
        ReadinessCheck check = ReadinessCheck.of("X", "k", ReadinessStatus.FAIL, params, null);
        params.put("b", "2");
        assertEquals(Map.of("a", "1"), check.params());
        assertThrows(UnsupportedOperationException.class, () -> check.params().put("c", "3"));
        Map<String, String> withNull = new HashMap<>();
        withNull.put("a", null);
        assertThrows(NullPointerException.class, () -> ReadinessCheck.of("X", "k", ReadinessStatus.FAIL, withNull, null));
    }

    @Test
    void reportCopiesItsChecks() {
        assertEquals(List.of(), new ReadinessReport("s", "A", "t", Instant.EPOCH, null).checks());
    }

    @Test
    void runnerKeepsOrderAndIsolatesAThrowingOrNullCheck() {
        List<ReadinessCheck> results = ReadinessCheckRunner.runAll(List.of(
                new ReadinessCheckRunner.CheckTask("A", "a", "/a", () -> {
                    throw new IllegalStateException("boom");
                }),
                new ReadinessCheckRunner.CheckTask("B", "b", "/b", () -> ReadinessCheck.of("B", "b", ReadinessStatus.PASS, null, "/b")),
                new ReadinessCheckRunner.CheckTask("C", "c", "/c", () -> null)), Duration.ofSeconds(2));

        assertEquals(List.of("A", "B", "C"), results.stream().map(ReadinessCheck::id).toList());
        assertEquals(ReadinessStatus.UNKNOWN, results.get(0).status());
        assertEquals("a.unknown", results.get(0).messageKey());
        assertEquals("/a", results.get(0).fixPath());
        assertEquals(Map.of("reason", "EVALUATION_FAILED"), results.get(0).params());
        assertEquals(ReadinessStatus.PASS, results.get(1).status());
        assertEquals(ReadinessStatus.UNKNOWN, results.get(2).status());
    }

    @Test
    void timeBudgetDefaultsToTwoSecondsWhenMissingOrNotPositive() {
        assertEquals(Duration.ofSeconds(2), new ReadinessProperties(null).timeBudget());
        assertEquals(Duration.ofSeconds(2), new ReadinessProperties(Duration.ZERO).timeBudget());
        assertEquals(Duration.ofSeconds(2), new ReadinessProperties(Duration.ofSeconds(-1)).timeBudget());
        assertEquals(Duration.ofMillis(1500), new ReadinessProperties(Duration.ofMillis(1500)).timeBudget());
    }
}
