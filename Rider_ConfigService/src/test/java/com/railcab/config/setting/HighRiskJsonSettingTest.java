package com.railcab.config.setting;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * A HIGH-risk setting whose value is a nested JSON object (the shape of {@code driverEarnings.incentives}), changed
 * over HTTP exactly as the AdminWeb sends it: it must go to maker-checker (202) and leave the value untouched.
 */
class HighRiskJsonSettingTest extends ConfigIntegrationTest {

    private static final String BASE = "/api/v1/config";

    private static final String BODY = "{\"scope\":\"GLOBAL\",\"value\":{\"highRating\":{\"minRating\":4.8,\"bonus\":150},"
            + "\"tripCount\":[{\"trips\":10,\"bonus\":200},{\"trips\":20,\"bonus\":250},{\"trips\":30,\"bonus\":500}],"
            + "\"zeroCancellation\":{\"trips\":20,\"bonus\":200}},\"reason\":\"test\"}";

    @Test
    void aNestedJsonChangeOfAHighRiskSettingIsAcceptedForApproval() {
        Reply put = admin("PUT", BASE + "/settings/t.highJson", BODY);

        assertThat(put.status()).as("body: %s", put.body()).isEqualTo(202);
        assertThat(workflow.last().submission().subjectId()).contains("t.highJson");
    }

    @Test
    void theSameChangeWithAnEffectiveFromDateIsAccepted() {
        String withDate = BODY.replace("\"reason\":\"test\"",
                "\"reason\":\"test\",\"effectiveFrom\":\"2099-10-06T20:46:00.000Z\"");
        Reply put = admin("PUT", BASE + "/settings/t.highJson", withDate);

        assertThat(put.status()).as("body: %s", put.body()).isEqualTo(202);
    }

    @Test
    void theSettingCanBeReadBackAfterTheSubmission() {
        admin("PUT", BASE + "/settings/t.highJson", BODY);
        Reply detail = admin("GET", BASE + "/settings/t.highJson", null);

        assertThat(detail.status()).as("body: %s", detail.body()).isEqualTo(200);
    }
}
