package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.integration.nms.NmsMessage;
import com.rider.onboardingservice.integration.nms.NmsNotificationClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** The applicant is told, on the channels they can be reached on, about each outcome. */
class ApplicantNotifierTest {

    private NmsNotificationClient nms;
    private OnboardingSubmissionEntity submission;

    @BeforeEach
    void setUp() {
        nms = mock(NmsNotificationClient.class);
        submission = new OnboardingSubmissionEntity();
        submission.setId("sub-1");
        submission.setTypeCode("DRIVER");
        submission.setReference("DRV-2026-000042");
        submission.setAnswers("{\"fullName\":\"Asha Rao\",\"email\":\"asha@example.com\",\"mobile\":\"+919876543210\"}");
    }

    private ApplicantNotifier notifier(boolean enabled, String channels) {
        return new ApplicantNotifier(nms, new ObjectMapper(), enabled, channels, Runnable::run);
    }

    private NmsMessage sent() {
        ArgumentCaptor<NmsMessage> captor = ArgumentCaptor.forClass(NmsMessage.class);
        verify(nms).send(captor.capture());
        return captor.getValue();
    }

    @Test
    void aReturnedApplicationTellsTheApplicantWhatToFixOnEmailAndSms() {
        notifier(true, "EMAIL,SMS").returned(submission, "Licence photo is blurry");

        NmsMessage message = sent();
        assertEquals(ApplicantNotifier.RETURNED, message.event());
        assertEquals(List.of("asha@example.com"), message.toEmail());
        assertEquals("+919876543210", message.toPhone());
        assertEquals(List.of("EMAIL", "SMS"), message.channels());
        assertEquals("Asha Rao", message.variables().get("applicantName"));
        assertEquals("DRV-2026-000042", message.variables().get("reference"));
        assertEquals("Driver", message.variables().get("typeName"));
        assertEquals("Licence photo is blurry", message.variables().get("reason"));
        assertNull(message.userIds());
    }

    @Test
    void channelsTheApplicantHasNoAddressForAreSkipped() {
        submission.setAnswers("{\"fullName\":\"Asha Rao\",\"mobile\":\"9876543210\"}");   // no email

        notifier(true, "EMAIL,SMS,WHATSAPP").received(submission);

        NmsMessage message = sent();
        assertEquals(List.of("SMS", "WHATSAPP"), message.channels());
        assertNull(message.toEmail());
    }

    @Test
    void anApprovalAlsoReachesTheNewAccountByPushAndInApp() {
        submission.setSubjectId("user-77");

        notifier(true, "EMAIL,FCM_PUSH,IN_APP").approved(submission);

        NmsMessage message = sent();
        assertEquals(List.of("EMAIL", "FCM_PUSH", "IN_APP"), message.channels());
        assertEquals(List.of("user-77"), message.userIds());
    }

    @Test
    void beforeApprovalPushAndInAppAreNotAttemptedBecauseThereIsNoAccount() {
        submission.setSubjectId("some-temporary-id");

        notifier(true, "FCM_PUSH,IN_APP").rejected(submission, "Documents do not match");

        verify(nms, never()).send(any());
    }

    @Test
    void nothingIsSentWhenSwitchedOffOrNoChannelsAreConfigured() {
        notifier(false, "EMAIL,SMS").received(submission);
        notifier(true, "").received(submission);
        notifier(true, "TELEGRAM").received(submission);

        verify(nms, never()).send(any());
    }

    @Test
    void mobileNumbersAreMadeIntoTheE164FormNmsNeeds() {
        assertEquals("+919876543210", ApplicantNotifier.smsRecipient("+919876543210"));
        assertEquals("+919876543210", ApplicantNotifier.smsRecipient("9876543210"));
        assertEquals("+919876543210", ApplicantNotifier.smsRecipient("+91 98765 43210"));
        assertEquals("+14155552671", ApplicantNotifier.smsRecipient("+1 415 555 2671"));
        assertEquals("+971501234567", ApplicantNotifier.smsRecipient("+971501234567"));
        assertNull(ApplicantNotifier.smsRecipient("12345"));
        assertNull(ApplicantNotifier.smsRecipient("garbage"));
        assertNull(ApplicantNotifier.smsRecipient(null));
        assertEquals("Driver", ApplicantNotifier.typeName("DRIVER"));
        assertEquals("Fleet owner", ApplicantNotifier.typeName("FLEET_OWNER"));
    }
}
