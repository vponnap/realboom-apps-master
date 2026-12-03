package com.rider.onboardingservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.rider.onboardingservice.config.SelfRegistrationProperties;
import com.rider.onboardingservice.exception.SelfRegistrationException;
import com.rider.onboardingservice.integration.provisioning.SelfRegisterVerificationClient;

/** The rules of the public matrimony sign-up, and that no other onboarding type is touched. */
class SelfRegistrationGateTest {
    private static final String TYPE = "MATRIMONY_MEMBER";
    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private SelfRegisterVerificationClient verification;
    private MutableClock clock;

    /** A clock the test can move. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-10-26T10:00:00Z");

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }

        void advance(Duration by) {
            now = now.plus(by);
        }
    }

    @BeforeEach
    void setUp() {
        verification = mock(SelfRegisterVerificationClient.class);
        clock = new MutableClock();
    }

    private SelfRegistrationGate gate(SelfRegistrationProperties properties) {
        return new SelfRegistrationGate(properties, verification, clock);
    }

    private static SelfRegistrationProperties props(boolean enabled, boolean verify, boolean review, boolean legacy, int perHour) {
        return new SelfRegistrationProperties(enabled, verify, review, legacy, perHour, true, 18);
    }

    @Test
    void documentFieldsAreDeferredOnlyForThePublicSignUpAndOnlyWhileTheSwitchIsOn() {
        assertTrue(gate(SelfRegistrationProperties.defaults()).defersDocumentFields(TYPE));
        assertFalse(gate(SelfRegistrationProperties.defaults()).defersDocumentFields("DRIVER"));
        assertFalse(gate(new SelfRegistrationProperties(true, true, false, false, 10, false, 18)).defersDocumentFields(TYPE));
    }

    @Test
    void onlyTheMatrimonyMemberTypeIsCoveredAndOtherTypesAreNeverLimitedOrBlocked() {
        SelfRegistrationGate gate = gate(props(false, true, true, false, 1));

        assertTrue(gate.applies(TYPE));
        assertFalse(gate.applies("DRIVER"));
        assertFalse(gate.applies(null));
        gate.beforeCreate("DRIVER", "203.0.113.5");
        gate.beforeCreate("DRIVER", "203.0.113.5");
    }

    @Test
    void theKillSwitchRefusesNewSignUpsAndSubmissionsWithAMachineReadableCode() {
        SelfRegistrationGate gate = gate(props(false, true, false, false, 10));

        SelfRegistrationException create = assertThrows(SelfRegistrationException.class, () -> gate.beforeCreate(TYPE, "203.0.113.5"));
        SelfRegistrationException submit = assertThrows(SelfRegistrationException.class, gate::requireEnabled);

        assertEquals(HttpStatus.FORBIDDEN, create.getStatus());
        assertEquals("SELF_REGISTRATION_DISABLED", create.getErrorCode());
        assertEquals("SELF_REGISTRATION_DISABLED", submit.getErrorCode());
    }

    @Test
    void oneAddressCanOnlyStartSoManySignUpsAnHourAndTheWindowSlides() {
        SelfRegistrationGate gate = gate(props(true, true, false, false, 2));

        gate.beforeCreate(TYPE, "203.0.113.5");
        gate.beforeCreate(TYPE, "203.0.113.5");
        SelfRegistrationException limited = assertThrows(SelfRegistrationException.class, () -> gate.beforeCreate(TYPE, "203.0.113.5"));
        gate.beforeCreate(TYPE, "198.51.100.1");

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, limited.getStatus());
        assertEquals("SIGNUP_RATE_LIMITED", limited.getErrorCode());
        clock.advance(Duration.ofMinutes(61));
        gate.beforeCreate(TYPE, "203.0.113.5");
        gate.beforeCreate(TYPE, null);
        gate.beforeCreate(TYPE, " ");
    }

    @Test
    void theTokenIsSpentOnceForTheNormalizedEmailAndTheApplication() {
        when(verification.spend("jane@example.com", "tok", APP)).thenReturn(true);
        SelfRegistrationGate gate = gate(SelfRegistrationProperties.defaults());

        assertEquals("jane@example.com", gate.verifyEmail("  Jane@Example.com ", " tok ", null));
        verify(verification).spend("jane@example.com", "tok", APP);
    }

    @Test
    void aMissingWrongOrUsedTokenIsRefusedAsEmailNotVerified() {
        when(verification.spend(anyString(), anyString(), anyString())).thenReturn(false);
        SelfRegistrationGate gate = gate(SelfRegistrationProperties.defaults());

        for (String token : new String[] {null, "", " ", "wrong"}) {
            SelfRegistrationException refused = assertThrows(SelfRegistrationException.class,
                    () -> gate.verifyEmail("jane@example.com", token, null));
            assertEquals(HttpStatus.BAD_REQUEST, refused.getStatus());
            assertEquals("EMAIL_NOT_VERIFIED", refused.getErrorCode());
        }
        assertThrows(SelfRegistrationException.class, () -> gate.verifyEmail(null, "tok", null));
        assertThrows(SelfRegistrationException.class, () -> gate.verifyEmail(" ", "tok", null));
    }

    @Test
    void aResubmitForTheSameVerifiedAddressDoesNotSpendAnotherToken() {
        SelfRegistrationGate gate = gate(SelfRegistrationProperties.defaults());

        assertEquals("jane@example.com", gate.verifyEmail("Jane@example.com", null, "jane@example.com"));
        verify(verification, never()).spend(anyString(), anyString(), anyString());
        assertThrows(SelfRegistrationException.class, () -> gate.verifyEmail("other@example.com", null, "jane@example.com"));
    }

    @Test
    void withVerificationSwitchedOffNothingIsCheckedAndTheEarlierProofIsKept() {
        SelfRegistrationGate gate = gate(props(true, false, false, false, 10));

        assertNull(gate.verifyEmail("jane@example.com", null, null));
        assertEquals("kept@example.com", gate.verifyEmail("jane@example.com", null, "kept@example.com"));
        verify(verification, never()).spend(anyString(), anyString(), anyString());
    }

    @Test
    void afterApprovalTheMemberIsSentTheSetPasswordCodeUnlessLegacyOrAnotherType() {
        gate(SelfRegistrationProperties.defaults()).afterApproval(TYPE, " Jane@Example.com ");
        verify(verification).sendSetPasswordCode("jane@example.com");

        org.mockito.Mockito.clearInvocations(verification);
        gate(SelfRegistrationProperties.defaults()).afterApproval("DRIVER", "jane@example.com");
        gate(SelfRegistrationProperties.defaults()).afterApproval(TYPE, " ");
        gate(SelfRegistrationProperties.defaults()).afterApproval(TYPE, null);
        gate(props(true, true, false, true, 10)).afterApproval(TYPE, "jane@example.com");
        verify(verification, never()).sendSetPasswordCode(anyString());
    }

    @Test
    void reviewAndThePasswordPolicyFollowTheirSettings() {
        assertFalse(gate(SelfRegistrationProperties.defaults()).reviewRequired());
        assertFalse(gate(SelfRegistrationProperties.defaults()).emailsTemporaryPassword());
        assertTrue(gate(props(true, true, true, true, 10)).reviewRequired());
        assertTrue(gate(props(true, true, true, true, 10)).emailsTemporaryPassword());
        String details = gate(SelfRegistrationProperties.defaults()).signInDetails();
        assertTrue(details.contains("Forgot password") && !details.toLowerCase().contains("temporary password:"));
    }
}
