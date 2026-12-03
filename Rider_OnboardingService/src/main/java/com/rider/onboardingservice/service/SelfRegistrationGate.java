package com.rider.onboardingservice.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.rider.onboardingservice.config.SelfRegistrationProperties;
import com.rider.onboardingservice.exception.SelfRegistrationException;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.integration.provisioning.SelfRegisterVerificationClient;

/**
 * The rules that apply only to the public matrimony sign-up: whether it is open, how many sign-ups one client address may
 * start, whether the applicant proved they own the email, whether a person reviews the application, and whether a password
 * is ever emailed. Other onboarding types are never touched ({@link #applies}).
 *
 * <p>The per-address counter lives in memory (bounded, per instance): it blunts a script hammering one instance and is backed
 * by the gateway's own limits; it is not a replacement for them.
 */
@Component
public class SelfRegistrationGate {

    /** The answer key the form puts the verification token under. It is spent at submit and removed from the stored answers. */
    public static final String TOKEN_ANSWER_KEY = "emailVerificationToken";

    /** Error codes returned to the form. */
    public static final String ERROR_DISABLED = "SELF_REGISTRATION_DISABLED";
    public static final String ERROR_EMAIL_NOT_VERIFIED = "EMAIL_NOT_VERIFIED";
    public static final String ERROR_RATE_LIMITED = "SIGNUP_RATE_LIMITED";

    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int MAX_TRACKED_ADDRESSES = 10_000;

    private final SelfRegistrationProperties properties;
    private final SelfRegisterVerificationClient verification;
    private final Clock clock;
    private final Map<String, Deque<Instant>> starts = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<Instant>> eldest) {
            return size() > MAX_TRACKED_ADDRESSES;
        }
    };

    public SelfRegistrationGate(SelfRegistrationProperties properties, SelfRegisterVerificationClient verification, Clock clock) {
        this.properties = properties;
        this.verification = verification;
        this.clock = clock;
    }

    /** True for the public matrimony sign-up, the only type these rules concern. */
    public boolean applies(String typeCode) {
        return ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE.equals(typeCode);
    }

    /**
     * True when required document fields (the live selfie) are not demanded at submit for this type: the public web sign-up
     * has no account to upload them to, so the member adds them after signing in. Only for the public sign-up type.
     */
    public boolean defersDocumentFields(String typeCode) {
        return applies(typeCode) && properties.deferDocumentFields();
    }

    /** Youngest age in years a public sign-up may have (0 = no check). */
    public int minimumAgeYears() {
        return properties.minimumAgeYears();
    }

    /** Refuses a new sign-up while the kill switch is on, and one client address starting too many. */
    public void beforeCreate(String typeCode, String clientAddress) {
        if (!applies(typeCode)) {
            return;
        }
        requireEnabled();
        Instant now = clock.instant();
        synchronized (starts) {
            Deque<Instant> recent = starts.computeIfAbsent(StringUtils.hasText(clientAddress) ? clientAddress : "unknown", key -> new ArrayDeque<>());
            while (!recent.isEmpty() && recent.peekFirst().isBefore(now.minus(WINDOW))) {
                recent.pollFirst();
            }
            if (recent.size() >= properties.maxSubmissionsPerAddressPerHour()) {
                throw new SelfRegistrationException(HttpStatus.TOO_MANY_REQUESTS, ERROR_RATE_LIMITED,
                        "Too many sign-ups were started from this address. Please try again later.");
            }
            recent.addLast(now);
        }
    }

    /** Refuses to submit while the kill switch is on. */
    public void requireEnabled() {
        if (!properties.enabled()) {
            throw new SelfRegistrationException(HttpStatus.FORBIDDEN, ERROR_DISABLED, "Creating an account is not available right now.");
        }
    }

    /**
     * Makes sure the applicant controls the email in their answers: spends the verification token they submitted, unless this
     * submission was already verified for the same address (a resubmit after a failed account step).
     *
     * @param alreadyVerifiedFor the address a previous submit verified, or null
     * @return the address now verified, to be remembered on the submission; null when verification is switched off
     */
    public String verifyEmail(String email, String token, String alreadyVerifiedFor) {
        if (!properties.requireEmailVerification()) {
            return alreadyVerifiedFor;
        }
        String address = email == null ? "" : email.trim().toLowerCase();
        if (!address.isEmpty() && address.equals(alreadyVerifiedFor)) {
            return alreadyVerifiedFor;
        }
        if (address.isEmpty() || !StringUtils.hasText(token)
                || !verification.spend(address, token.trim(), ApplicationProvisioningConstants.MATRIMONY_APPLICATION_CODE)) {
            throw new SelfRegistrationException(HttpStatus.BAD_REQUEST, ERROR_EMAIL_NOT_VERIFIED,
                    "Please verify your email address with the code we send you, then submit again.");
        }
        return address;
    }

    /**
     * Once the account exists, emails the new member the code they use to choose their own password. Nothing is sent when the
     * legacy emailed password is on (that message carries the sign-in details) or for any other onboarding type.
     */
    public void afterApproval(String typeCode, String email) {
        if (!applies(typeCode) || properties.legacyEmailedPassword() || !StringUtils.hasText(email)) {
            return;
        }
        verification.sendSetPasswordCode(email.trim().toLowerCase());
    }

    /** Whether a person reviews a sign-up (the setting here wins over the type's own switch). */
    public boolean reviewRequired() {
        return properties.reviewRequired();
    }

    /** True when a temporary password is still emailed with the approval (the old behaviour, off by default). */
    public boolean emailsTemporaryPassword() {
        return properties.legacyEmailedPassword();
    }

    /** What the approval message tells a member of the public sign-up about signing in: no password, a code to choose their own. */
    public String signInDetails() {
        return "Your account is ready. To choose your password, open the sign-in page, select \"Forgot password\" and enter the "
                + "one-time code we email you. You can also sign in with a one-time code sent to your email.";
    }
}
