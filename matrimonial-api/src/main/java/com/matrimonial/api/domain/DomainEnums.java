package com.matrimonial.api.domain;

public final class DomainEnums {

    private DomainEnums() {
    }

    public enum Gender {
        MALE,
        FEMALE;

        /**
         * The only gender a profile is ever shown, in suggestions and in search alike.
         * Lives on the enum rather than in one service because both MatchingService and
         * SearchService need it and the two must not drift - search having its own idea
         * of this (in practice: no idea at all) is what let same-gender profiles show up
         * in results.
         */
        public Gender opposite() {
            return this == MALE ? FEMALE : MALE;
        }
    }

    public enum MaritalStatus {
        NEVER_MARRIED,
        DIVORCED,
        WIDOWED,
        AWAITING_DIVORCE
    }

    public enum VisibilityLevel {
        ALL,
        MATCHES_ONLY,
        NONE
    }

    public enum InterestStatus {
        PENDING,
        ACCEPTED,
        DECLINED
    }

    /**
     * A MutualMatch is created once an Interest is accepted; it - not the Interest's
     * ACCEPTED status - is the authoritative "these two are a match" signal, so that
     * unmatching (UNMATCHED) can revoke match privileges without erasing the Interest's
     * own accept/decline history.
     */
    public enum MutualMatchStatus {
        ACTIVE,
        UNMATCHED
    }

    public enum Role {
        CUSTOMER,
        OPS,
        /** Created by Ops; refers or adds customers and earns credits when they are activated. */
        AGENT
    }

    public enum ReviewStatus {
        PENDING_REVIEW,
        APPROVED,
        REJECTED,
        /** A profile whose owner is married (an approved success story from a confirmed marriage): not shown anywhere, kept for the record. */
        MARRIED
    }

    public enum DevicePlatform {
        WEB,
        ANDROID,
        IOS
    }

    public enum ReportReason {
        INAPPROPRIATE_PHOTOS,
        FAKE_PROFILE,
        HARASSMENT,
        SPAM,
        OTHER
    }

    public enum ReportStatus {
        PENDING,
        ACTIONED,
        DISMISSED
    }

    public enum Diet {
        VEGETARIAN,
        NON_VEGETARIAN,
        EGGETARIAN,
        VEGAN
    }

    public enum BodyType {
        SLIM,
        AVERAGE,
        ATHLETIC,
        HEAVY
    }

    public enum FamilyType {
        NUCLEAR,
        JOINT
    }

    public enum FamilyValues {
        TRADITIONAL,
        MODERATE,
        LIBERAL
    }

    public enum ProfileCreatedBy {
        SELF,
        PARENT,
        SIBLING,
        RELATIVE,
        FRIEND
    }

    public enum ConfigCategory {
        COMMUNITY,
        RELIGION,
        EDUCATION,
        PROFESSION,
        MOTHER_TONGUE,
        GOTHRAM,
        NAKSHATRA,
        COUNTRY,
        /** Its {@code parentValue} is the country it is in. */
        STATE,
        /** Its {@code parentValue} is the state it is in. */
        CITY
    }

    public enum AccountStatus {
        ACTIVE,
        DEACTIVATED,
        DELETED,

        /**
         * Ops-only, permanent-until-reversed deactivation applied by another ops user
         * (OpsUserService.deactivate) - distinct from DEACTIVATED, which is the
         * customer-facing self-service status that a successful login auto-reactivates.
         * SUSPENDED must never auto-reactivate on login, see AuthService.issueTokenFor.
         */
        SUSPENDED,

        /**
         * Where every new customer starts: can log in and build a profile, but cannot send
         * interests or reveal contacts until Ops activates the account after confirming the
         * offline payment (no payment gateway in this phase) - see CustomerActivationService.
         */
        PENDING_ACTIVATION
    }

    /** How a customer's account came to exist: they signed up themselves, an agent added them, or Ops did. */
    public enum RegistrationSource {
        SELF,
        AGENT,
        OPS
    }

    public enum Language {
        EN,
        HI,
        TE,
        TA,
        KN,
        ML,
        OR
    }

    public enum OpsNotificationType {
        PROFILE_PENDING_REVIEW,
        REPORT_PENDING,
        SUCCESS_STORY_PENDING,
        /** A customer of an agent-led organization asked their agent to be introduced to someone (the REQUESTED proposal waits for the agents). */
        AGENT_REQUEST
    }

    /** Every push.* event NotificationService can send - see NotificationPreference. */
    public enum NotificationType {
        NEW_INTEREST,
        INTEREST_ACCEPTED,
        NEW_MATCH,
        NEW_MESSAGE,
        /** To an agent: a customer asked to be introduced to someone, or someone asked about the agent's customer. Always push. */
        AGENT_REQUEST,
        /** To a customer: an introduction their agent is arranging moved forward (a meeting, a fixed marriage) or will not go ahead. Always push. */
        INTRODUCTION_UPDATE
    }

    /**
     * Every ops action recorded in AuditLog. Deliberately covers only the security/policy-
     * sensitive decisions (profile/report/success-story review outcomes, ops account
     * suspension) - RmNote is already its own append-only trail, and low-stakes config
     * tweaks (PlatformConfigOption) don't need one.
     */
    public enum AuditAction {
        PAYMENT_STATUS_OVERRIDDEN,
        PAYMENT_REFUNDED,
        PROFILE_APPROVED,
        PROFILE_REJECTED,
        REPORT_ACTIONED,
        REPORT_DISMISSED,
        SUCCESS_STORY_APPROVED,
        SUCCESS_STORY_REJECTED,
        OPS_USER_SUSPENDED,
        CUSTOMER_ACCOUNT_WARNED,
        CUSTOMER_ACCOUNT_SUSPENDED,
        CUSTOMER_ACTIVATED,
        CUSTOMER_CREDITS_GRANTED,
        AGENT_CREATED,
        AGENT_REFERRAL_REWARDED,
        WALLET_POSTING_REPLAYED
    }

    public enum AuditEntityType {
        PAYMENT_TRANSACTION,
        PROFILE,
        REPORT,
        SUCCESS_STORY,
        OPS_USER,
        USER
    }

    /**
     * The real consequence (if any) applied to the reported customer's account when a
     * report is actioned - distinct from the Report's own PENDING/ACTIONED/DISMISSED status,
     * which only tracks the moderation *decision*, not its *enforcement*. NONE is the default
     * so existing "action" calls that only wanted to log notes keep working unchanged.
     */
    public enum ReportEnforcementAction {
        NONE,
        WARNING,
        SUSPEND_ACCOUNT
    }

    /**
     * Combines the two verification flags (email, at-least-one-verified-photo) into a single trust badge - see
     * ProfileVerificationCalculator. A mobile number does not count towards it.
     */
    public enum ProfileVerificationLevel {
        UNVERIFIED,
        PARTIALLY_VERIFIED,
        FULLY_VERIFIED
    }

    /** Per-event-type delivery channel choice - see NotificationPreference. */
    public enum NotificationChannel {
        PUSH,
        EMAIL,
        SMS,
        NONE
    }

    /**
     * Which processor actually ran a PaymentTransaction. DEV_LOGGING auto-approves
     * everything (mirrors the dev-placeholder-lets-it-boot pattern used by SMS/email/push) -
     * RAZORPAY/PAYU/TOUCAN call the real gateway and, unlike DEV_LOGGING, deliberately do
     * NOT no-op when unconfigured (a silently-faked payment success would be dangerous) -
     * see each PaymentGatewayClient implementation's Javadoc.
     */
    public enum PaymentGatewayType {
        DEV_LOGGING,
        RAZORPAY,
        PAYU,
        TOUCAN,
        /** Money collected by hand (cash/UPI/bank) and settled by Ops - never goes through a gateway client. */
        OFFLINE
    }

    /**
     * CREATED - the transaction row exists but the gateway session hasn't been created yet.
     * PENDING - a gateway session was created; waiting on the customer/gateway.
     * SUCCEEDED/FAILED/CANCELLED/EXPIRED are terminal - once set, the transaction never
     * transitions again (see PaymentTransactionService).
     */

    /**
     * How the client is expected to finish a checkout it just started. Needed because a
     * null redirectUrl is ambiguous on its own: the dev/logging gateway has nothing to pay
     * (safe to confirm at once) while Razorpay also returns no hosted page yet still needs
     * a real payment through its client-side checkout widget. Clients previously inferred
     * "auto-approved" from the null and confirmed unpaid orders, which surfaced as
     * PAYMENT_NOT_SUCCEEDED.
     *
     * AUTO_CONFIRM - nothing to pay; call confirm immediately (dev/logging gateway).
     * REDIRECT     - open redirectUrl, then confirm once the customer returns.
     * FORM_POST    - POST formFields to redirectUrl, then confirm (PayU).
     * CLIENT_SDK   - hand gatewayReference to the gateway's own client-side widget
     *                (Razorpay checkout); never confirm before it reports success.
     */
    public enum CheckoutCompletionMode {
        AUTO_CONFIRM,
        REDIRECT,
        FORM_POST,
        CLIENT_SDK
    }

    /**
     * A refund's own lifecycle, deliberately separate from PaymentStatus - the payment stays
     * SUCCEEDED even after the money goes back, because it genuinely happened. PENDING covers
     * a gateway that accepts the refund but settles it asynchronously.
     */
    /**
     * GATEWAY refunds are sent through the payment provider's API. MANUAL records a refund
     * already issued outside this system (the provider's own dashboard, a bank transfer) so
     * the entitlement reversal and audit trail still happen here - the only route available
     * for a gateway this codebase has no refund integration with.
     */
    public enum RefundMode {
        GATEWAY,
        MANUAL
    }

    public enum RefundStatus {
        PENDING,
        SUCCEEDED,
        FAILED
    }

    public enum PaymentStatus {
        CREATED,
        PENDING,
        SUCCEEDED,
        FAILED,
        CANCELLED,
        EXPIRED
    }

    /** What a PaymentTransaction's referenceId points at - see PaymentTransaction.referenceId. */
    public enum PaymentTransactionType {
        SUBSCRIPTION,
        CREDIT_PACK,
        /** The one-off fee for onboarding a customer, collected offline - see OfflinePaymentService. */
        ONBOARDING_FEE
    }

    /** How an agent or Ops received an offline payment. */
    public enum OfflinePaymentMode {
        CASH,
        UPI,
        BANK_TRANSFER,
        CHEQUE,
        OTHER
    }

    /**
     * ACTIVE while expiresAt is in the future; EXPIRED once it passes (checked at read time,
     * not a scheduled job); CANCELLED ends entitlement immediately regardless of expiresAt -
     * see SubscriptionService.
     */
    /** The membership levels a plan can belong to, lowest first; several plans (durations) may share one tier. */
    public enum PlanTier {
        SILVER,
        GOLD,
        PLATINUM
    }

    public enum SubscriptionStatus {
        ACTIVE,
        EXPIRED,
        CANCELLED
    }

    /**
     * What a consumable credit unlocks one use of - CONTACT_REVEAL spends one credit to see
     * a single match's contact info without a subscription; EXTRA_INTEREST spends one credit
     * to send one interest beyond the free cap. See CreditPack/CreditBalance.
     */
    public enum CreditType {
        CONTACT_REVEAL,
        EXTRA_INTEREST,
        PROFILE_BOOST
    }
}
