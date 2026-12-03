package com.rider.onboardingservice.service;

import java.time.Duration;
import java.util.List;

/** Fixed values of the onboarding application services. */
public final class OnboardingConstants {

    /** Base NMS events sent to applicants (a type may use a prefixed variant). */
    public static final String EVENT_RECEIVED = "ONBOARDING_RECEIVED";
    public static final String EVENT_RETURNED = "ONBOARDING_RETURNED";
    public static final String EVENT_APPROVED = "ONBOARDING_APPROVED";
    public static final String EVENT_REJECTED = "ONBOARDING_REJECTED";

    /** Notification channels known to NMS, in the order they are offered. */
    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final String CHANNEL_SMS = "SMS";
    public static final String CHANNEL_WHATSAPP = "WHATSAPP";
    public static final String CHANNEL_FCM_PUSH = "FCM_PUSH";
    public static final String CHANNEL_IN_APP = "IN_APP";
    public static final List<String> KNOWN_CHANNELS =
            List.of(CHANNEL_EMAIL, CHANNEL_SMS, CHANNEL_WHATSAPP, CHANNEL_FCM_PUSH, CHANNEL_IN_APP);

    /** Workflow process used when an onboarding type names none. */
    public static final String DEFAULT_REVIEW_PROCESS_KEY = "generic-review";
    /** Two-step review process seeded for the built-in driver type. */
    public static final String DRIVER_REVIEW_PROCESS_KEY = "onboarding-two-step-review";
    /** Callback endpoint (relative to this service's own URL) that Workflow calls with the review decision. */
    public static final String WORKFLOW_CALLBACK_PATH = "/api/v1/internal/workflow-callback";

    /** DMS category used when a document field names none. */
    public static final String DEFAULT_DOCUMENT_CATEGORY = "onboarding";

    /** How long issued one-time credentials can be read back. */
    public static final Duration ISSUED_CREDENTIALS_LIFETIME = Duration.ofHours(24);

    /** Answer keys every onboarding form must collect: account creation and applicant notices read them. */
    public static final String ANSWER_MOBILE = "mobile";
    public static final String ANSWER_EMAIL = "email";

    /** Answer keys of the driver form that are copied onto the Rider_DispatchService profile on approval. */
    public static final String ANSWER_DATE_OF_BIRTH = "dateOfBirth";
    public static final String ANSWER_ACCOUNT_HOLDER_NAME = "accountHolderName";
    public static final String ANSWER_ACCOUNT_NUMBER = "accountNumber";
    public static final String ANSWER_IFSC_CODE = "ifscCode";
    public static final String ANSWER_BANK_NAME = "bankName";
    /** The driver's optional UPI id, sent inside the payout account. */
    public static final String ANSWER_UPI_ID = "upiId";

    /** Why granting the application to a driver account failed (the account stays; a retry repeats the grant). */
    public static final String MSG_APPLICATION_GRANT_FAILED = "Account was created but could not be given access to the app in its organization: ";
    public static final String MSG_APPLICATION_GRANT_OTHER_ACCOUNT = "Account was created but its phone number or email belongs to "
            + "another account in Rider_UAM, so app access was not granted. Check the accounts in Access management (users).";
    public static final String LABEL_MOBILE = "Mobile Number";
    public static final String LABEL_EMAIL = "Email Address";

    /** Maximum length of a text answer passed to Workflow as a variable. */
    public static final int MAX_WORKFLOW_VARIABLE_TEXT = 200;

    private OnboardingConstants() {
    }
}
