package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.integration.nms.NmsMessage;
import com.rider.onboardingservice.integration.nms.NmsNotificationClient;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Matrimony applicants get matrimony-branded messages; every other type keeps the original events. */
class MatrimonyApplicantNotifierTest {

    private final NmsNotificationClient nms = mock(NmsNotificationClient.class);

    private OnboardingSubmissionEntity submission(String typeCode) {
        OnboardingSubmissionEntity submission = new OnboardingSubmissionEntity();
        submission.setId("sub-1");
        submission.setTypeCode(typeCode);
        submission.setReference("MAT-2026-000001");
        submission.setAnswers("{\"fullName\":\"Asha Rao\",\"email\":\"asha@example.com\",\"mobile\":\"+919876543210\"}");
        return submission;
    }

    private String sentEvent() {
        ArgumentCaptor<NmsMessage> captor = ArgumentCaptor.forClass(NmsMessage.class);
        verify(nms).send(captor.capture());
        return captor.getValue().event();
    }

    @Test
    void matrimonyMemberOutcomesUseTheMatrimonyEvents() {
        new ApplicantNotifier(nms, new ObjectMapper(), true, "EMAIL,SMS", Runnable::run)
                .received(submission(ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE));

        assertEquals("MATRIMONY_ONBOARDING_RECEIVED", sentEvent());
    }

    @Test
    void theApprovalOfAPublicSignUpTellsTheMemberToChooseTheirOwnPasswordAndCarriesNoPassword() {
        ApplicantNotifier notifier = new ApplicantNotifier(nms, new ObjectMapper(), true, "EMAIL,SMS", Runnable::run);
        IssuedCredentials issued = new IssuedCredentials();
        issued.remember("user-1", "asha@example.com", "Temp#Pass123");
        org.springframework.test.util.ReflectionTestUtils.setField(notifier, "issuedCredentials", issued);
        org.springframework.test.util.ReflectionTestUtils.setField(notifier, "selfRegistration", new SelfRegistrationGate(
                com.rider.onboardingservice.config.SelfRegistrationProperties.defaults(),
                org.mockito.Mockito.mock(com.rider.onboardingservice.integration.provisioning.SelfRegisterVerificationClient.class),
                java.time.Clock.systemUTC()));
        OnboardingSubmissionEntity approved = submission(ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE);
        approved.setSubjectId("user-1");

        notifier.approved(approved);

        ArgumentCaptor<NmsMessage> captor = ArgumentCaptor.forClass(NmsMessage.class);
        verify(nms).send(captor.capture());
        String details = captor.getValue().variables().get("signInDetails");
        assertTrue(details.contains("Forgot password"));
        assertFalse(String.join(" ", captor.getValue().variables().values()).contains("Temp#Pass123"));
        assertEquals("", captor.getValue().variables().get("temporaryPassword"));
    }

    @Test
    void otherTypesKeepTheOriginalEvents() {
        new ApplicantNotifier(nms, new ObjectMapper(), true, "EMAIL,SMS", Runnable::run).received(submission("CUSTOMER"));

        assertEquals("ONBOARDING_RECEIVED", sentEvent());
    }

    @Test
    void everyBaseEventMapsToItsMatrimonyVariant() {
        for (String base : new String[]{ApplicantNotifier.RECEIVED, ApplicantNotifier.RETURNED,
                ApplicantNotifier.APPROVED, ApplicantNotifier.REJECTED}) {
            assertEquals("MATRIMONY_" + base,
                    ApplicationProvisioningConstants.notificationEventFor(ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE, base));
            assertEquals(base, ApplicationProvisioningConstants.notificationEventFor("DRIVER", base));
            assertEquals(base, ApplicationProvisioningConstants.notificationEventFor(null, base));
        }
    }
}
