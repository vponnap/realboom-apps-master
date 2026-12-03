package com.rider.onboardingservice.service;

import com.railcab.phone.PhoneNumbers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.integration.nms.NmsMessage;
import com.rider.onboardingservice.integration.nms.NmsNotificationClient;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Tells the applicant where their application stands, through Rider_NMS: received, returned for correction, approved
 * or rejected. The applicant has no account until approval, so before then only the email and mobile number from their
 * answers can be used; after approval their new account also reaches in-app and push. Best effort and off the request
 * thread: a notification failing never changes what happens to the application.
 */
@Slf4j
@Component
public class ApplicantNotifier {

    public static final String RECEIVED = OnboardingConstants.EVENT_RECEIVED;
    public static final String RETURNED = OnboardingConstants.EVENT_RETURNED;
    public static final String APPROVED = OnboardingConstants.EVENT_APPROVED;
    public static final String REJECTED = OnboardingConstants.EVENT_REJECTED;

    /** The NMS channel names the applicant can be reached on. */
    static final List<String> KNOWN_CHANNELS = OnboardingConstants.KNOWN_CHANNELS;

    private final NmsNotificationClient nms;
    private final ObjectMapper objectMapper;
    private final Executor executor;
    private final boolean enabled;
    private final OnboardingSettings settings;

    /** Optional (field-injected): the public sign-up rules; they decide whether the approval message carries a password. */
    @Autowired(required = false)
    private SelfRegistrationGate selfRegistration;

    /** Optional (field-injected): the one-time password of an account created at approval, for the approval message. */
    @Autowired(required = false)
    private IssuedCredentials issuedCredentials;

    @Autowired
    public ApplicantNotifier(NmsNotificationClient nms, ObjectMapper objectMapper,
                             @Value("${onboarding.notifications.enabled:true}") boolean enabled,
                             OnboardingSettings settings) {
        this(nms, objectMapper, enabled, settings, Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "onboarding-notify");
            thread.setDaemon(true);
            return thread;
        }));
    }

    ApplicantNotifier(NmsNotificationClient nms, ObjectMapper objectMapper, boolean enabled, String channels, Executor executor) {
        this(nms, objectMapper, enabled, new OnboardingSettings(channels), executor);
    }

    ApplicantNotifier(NmsNotificationClient nms, ObjectMapper objectMapper, boolean enabled, OnboardingSettings settings, Executor executor) {
        this.nms = nms;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.settings = settings;
        this.executor = executor;
    }

    public void received(OnboardingSubmissionEntity submission) {
        notify(submission, RECEIVED, null);
    }

    public void returned(OnboardingSubmissionEntity submission, String reason) {
        notify(submission, RETURNED, reason);
    }

    public void approved(OnboardingSubmissionEntity submission) {
        notify(submission, APPROVED, null);
    }

    public void rejected(OnboardingSubmissionEntity submission, String reason) {
        notify(submission, REJECTED, reason);
    }

    // ---- internals ---------------------------------------------------------------------------

    private void notify(OnboardingSubmissionEntity submission, String event, String reason) {
        List<String> channels = settings.notificationChannels();
        if (!enabled || channels.isEmpty()) {
            return;
        }
        // Copy what the message needs now: the entity belongs to a transaction that has ended by the time it is sent.
        Map<String, Object> answers = readAnswers(submission.getAnswers());
        String name = text(answers.get("fullName"));
        String email = text(answers.get("email"));
        String phone = smsRecipient(text(answers.get("mobile")));
        String userId = APPROVED.equals(event) ? submission.getSubjectId() : null;
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("applicantName", name == null ? "" : name);
        variables.put("reference", submission.getReference() == null ? "" : submission.getReference());
        variables.put("typeName", typeName(submission.getTypeCode()));
        variables.put("reason", reason == null ? "" : reason);
        if (APPROVED.equals(event)) {
            // A newly created account: the member signs in with their email and a one-time password (changed at first
            // sign-in), taken once from IssuedCredentials. A person who already had an account keeps their own sign-in.
            // The variables are always present, because NMS leaves an unknown {{placeholder}} as literal text.
            boolean ownPassword = selfRegistration != null && selfRegistration.applies(submission.getTypeCode())
                    && !selfRegistration.emailsTemporaryPassword();
            // The public sign-up never carries a password: the member chooses their own with an emailed one-time code.
            var issued = issuedCredentials == null || ownPassword ? java.util.Optional.<IssuedCredentials.Issued>empty()
                    : issuedCredentials.take(submission.getSubjectId());
            variables.put("loginEmail", issued.map(IssuedCredentials.Issued::loginEmail).filter(v -> v != null).orElse(""));
            variables.put("temporaryPassword", issued.map(IssuedCredentials.Issued::temporaryPassword).orElse(""));
            variables.put("signInDetails", ownPassword ? selfRegistration.signInDetails() : issued
                    .map(i -> "Sign in with your email " + (i.loginEmail() == null ? "" : i.loginEmail()) + " and this temporary password: "
                            + i.temporaryPassword() + ". You will be asked to choose a new password after you sign in.")
                    .orElse("Sign in with your existing account, or with a one-time code sent to your phone or email."));
        }

        List<String> usable = new ArrayList<>();
        for (String channel : channels) {
            boolean reachable = switch (channel) {
                case OnboardingConstants.CHANNEL_EMAIL -> email != null;
                case OnboardingConstants.CHANNEL_SMS, OnboardingConstants.CHANNEL_WHATSAPP -> phone != null;
                default -> userId != null;          // IN_APP, FCM_PUSH: only once there is an account
            };
            if (reachable) {
                usable.add(channel);
            }
        }
        if (usable.isEmpty()) {
            log.info("onboarding.notification.no-contact event={} reference={}", event, submission.getReference());
            return;
        }
        NmsMessage message = new NmsMessage(ApplicationProvisioningConstants.notificationEventFor(submission.getTypeCode(), event),
                variables, userId == null ? null : List.of(userId),
                email == null ? null : List.of(email), phone, usable);
        afterCommit(() -> nms.send(message));
    }

    /** Runs {@code work} on the notification thread once the surrounding transaction commits (or now, when there is none). */
    private void afterCommit(Runnable work) {
        Runnable guarded = () -> {
            try {
                executor.execute(() -> {
                    try {
                        work.run();
                    } catch (Exception e) {
                        log.warn("onboarding.notification.failed reason={}", e.getMessage());
                    }
                });
            } catch (Exception e) {
                log.warn("onboarding.notification.rejected reason={}", e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    guarded.run();
                }
            });
        } else {
            guarded.run();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readAnswers(String json) {
        try {
            return json == null || json.isBlank() ? Map.of() : objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static String text(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    /** "Driver" for DRIVER, "Customer" for CUSTOMER, a readable form of any other type code. */
    static String typeName(String typeCode) {
        if (typeCode == null || typeCode.isBlank()) {
            return "";
        }
        String lower = typeCode.trim().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    /**
     * The E.164 number NMS needs for SMS / WhatsApp: the apps send {@code +919876543210}; a bare 10-digit number is read as
     * the default region's. Null when it is not a valid phone number of any country.
     */
    static String smsRecipient(String raw) {
        return PhoneNumbers.toE164(raw).orElse(null);
    }

    static List<String> parseChannels(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> requested = Arrays.stream(raw.split(",")).map(s -> s.trim().toUpperCase()).toList();
        return KNOWN_CHANNELS.stream().filter(requested::contains).toList();
    }
}
