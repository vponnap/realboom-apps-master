package com.rider.onboardingservice.integration.provisioning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A readable reason from the matrimony API's validation answer. */
class ProfileRejectionMessagesTest {

    @Test
    void theFieldMessagesAreJoinedInsteadOfBadRequest() {
        String body = "{\"errorCode\":\"VALIDATION_ERROR\",\"fieldErrors\":{\"profile.dateOfBirth\":\"Date of birth must be in the past\","
                + "\"profile.gender\":\"Gender is required\"}}";
        assertEquals("Date of birth must be in the past; Gender is required", ProfileRejectionMessages.detail(body, "Bad Request"));
    }

    @Test
    void withoutFieldErrorsOrWithAnUnreadableBodyTheFallbackIsUsed() {
        assertEquals("Bad Request", ProfileRejectionMessages.detail(null, "Bad Request"));
        assertEquals("Bad Request", ProfileRejectionMessages.detail("  ", "Bad Request"));
        assertEquals("Bad Request", ProfileRejectionMessages.detail("not json", "Bad Request"));
        assertEquals("Bad Request", ProfileRejectionMessages.detail("{\"fieldErrors\":{}}", "Bad Request"));
        assertEquals("Bad Request", ProfileRejectionMessages.detail("{\"message\":\"x\"}", "Bad Request"));
    }

    @Test
    void aVeryLongDetailIsCut() {
        String body = "{\"fieldErrors\":{\"a\":\"" + "x".repeat(600) + "\"}}";
        assertEquals(ProfileRejectionMessages.MAX_DETAIL_LENGTH, ProfileRejectionMessages.detail(body, "Bad Request").length());
    }
}
