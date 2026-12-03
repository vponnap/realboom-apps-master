package com.railcab.uam.bootstrap;

import java.util.List;
import java.util.Map;

/**
 * Default permissions of the structural roles (DRIVER, CUSTOMER, AGENT) that UAM seeds at start-up, and the
 * version stamp that lets an existing role pick up newly added defaults once.
 */
public final class BootstrapRoleConstants {

    // CUSTOMER and DRIVER are structural user types (referenced directly by UamEnums.UserType,
    // registration/Google-auth default to them) -- every signup needs a working role immediately,
    // so unlike admin-panel business roles (MANAGER/ACCOUNTANT/SUPPORT/AUDITOR, no longer seeded
    // here at all -- a SUPER_ADMIN creates those dynamically via RoleController with whichever
    // privilege.json codes fit) these two are seeded once, structurally, same as SUPER_ADMIN.
    //
    // The gateway authorizes against the *most specific* privilege.json entry matching a request,
    // so a broad grant like BOOKINGS_DRIVER_ACCESS (/driver/**) does NOT cover a path that has its
    // own more specific entry (e.g. /booking/driver/{driverId}/earnings) -- each self-service
    // endpoint the Driver/Customer apps call needs its own code listed here. Deliberately left out:
    // admin/oversight codes, per-service catch-all *_READ/*_MANAGE (/api/v1/**) codes, pre-login
    // auth/OTP codes (public paths, the caller has no role yet), service-to-service callbacks and
    // webhooks, and catalog/config management (stations, fare configs, NMS templates/events).
    public static final List<String> DRIVER_PERMISSIONS = List.of(
            // Bookings (monolith) -- driver trip lifecycle, dashboard, profile, documents
            "BOOKINGS_DRIVER_ACCESS", "BOOKINGS_RIDES_ACCESS",
            "BOOKINGS_CALL_INITIATE", "BOOKINGS_CALL_DECLINE", "BOOKINGS_CALL_ANSWER", "BOOKINGS_CALL_END",
            "BOOKINGS_CHAT_SEND", "BOOKINGS_CHAT_READ", "BOOKINGS_CANCELLATION_REASON_LIST",
            "BOOKINGS_CONFIRM_CASH_PAYMENT",
            "BOOKINGS_DRIVER_ACCEPT_RIDE", "BOOKINGS_DRIVER_OTP_VERIFICATION", "BOOKINGS_DRIVER_EN_ROUTE",
            "BOOKINGS_DRIVER_ARRIVED", "BOOKINGS_DRIVER_UPDATE_LOCATION", "BOOKINGS_DRIVER_CANCEL_RIDE",
            "BOOKINGS_DRIVER_END_RIDE", "BOOKINGS_DRIVER_TOGGLE_STATUS", "BOOKINGS_DRIVER_SET_ONLINE_STATUS",
            "BOOKINGS_DRIVER_BOOKINGS_LIST", "BOOKINGS_DRIVER_STATUS_READ", "BOOKINGS_DRIVER_EARNINGS_READ",
            "BOOKINGS_DRIVER_TRIPS_TODAY_READ", "BOOKINGS_DRIVER_PROFILE_READ", "BOOKINGS_DRIVER_PROFILE_UPDATE",
            "BOOKINGS_DRIVER_DOCUMENTS_READ", "BOOKINGS_DRIVER_DOCUMENT_UPLOAD",
            "BOOKINGS_DRIVER_PROFILE_IMAGE_UPLOAD", "BOOKINGS_DRIVER_PROFILE_IMAGE_READ",
            "BOOKINGS_DRIVER_PENDING_OFFER_READ", "BOOKINGS_DRIVER_PAYMENTS_READ",
            "BOOKINGS_DRIVER_RIDE_REQUEST_EVENTS", "BOOKINGS_DRIVER_PERFORMANCE_READ",
            "BOOKINGS_DRIVER_PAYOUT_REQUEST", "BOOKINGS_DRIVER_PAYOUT_HISTORY_READ",
            "BOOKINGS_DRIVER_INCENTIVE_CALCULATE", "BOOKINGS_DRIVER_INCENTIVE_READ",
            "BOOKINGS_DRIVER_INCENTIVE_WEEKLY_READ",
            "BOOKINGS_RIDE_LIFECYCLE_READ", "BOOKINGS_RIDE_STATUS_READ", "BOOKINGS_INVOICE_READ",
            "BOOKINGS_SOS_ALERT",
            "BOOKINGS_MAPS_SEARCH", "BOOKINGS_MAPS_ROUTE", "BOOKINGS_MAPS_REVERSE_GEOCODE",
            "BOOKINGS_DRIVER_FCM_TOKEN_REGISTER", "BOOKINGS_DRIVER_FCM_TOKEN_DELETE",
            "BOOKINGS_STATION_LIST", "BOOKINGS_STATION_QUEUE_JOIN", "BOOKINGS_STATION_QUEUE_LEAVE",
            "BOOKINGS_STATION_QUEUE_READ",
            "BOOKINGS_SUPPORT_TICKET_CREATE", "BOOKINGS_SUPPORT_TICKET_LIST",
            "BOOKINGS_PROFILE_IMAGE_LOCAL_READ",
            "BOOKINGS_IRCTC_PNR_READ", "BOOKINGS_IRCTC_TRAIN_INFO_READ", "BOOKINGS_IRCTC_TRAIN_TRACK_READ",
            "BOOKINGS_IRCTC_LIVE_STATION_READ",
            // NMS -- in-app notifications + device tokens
            "NMS_IN_APP_ACCESS", "NMS_DEVICES_ACCESS",
            "NMS_DEVICE_FCM_TOKEN_REGISTER", "NMS_DEVICE_FCM_TOKEN_DELETE",
            "NMS_IN_APP_NOTIFICATION_LIST", "NMS_IN_APP_NOTIFICATION_UNREAD_COUNT",
            "NMS_IN_APP_NOTIFICATION_MARK_READ", "NMS_IN_APP_NOTIFICATION_MARK_ALL_READ", "NMS_IN_APP_WS_CONNECT",
            // Rider_RideService -- driver side of the ride lifecycle
            "RIDER_RIDE_DRIVER_ACCESS", "RIDE_DRIVER_ACTIVE_READ",
            "RIDE_CALL_INITIATE", "RIDE_CALL_DECLINE", "RIDE_CALL_ANSWER", "RIDE_CALL_END",
            "RIDE_CHAT_SEND", "RIDE_CHAT_READ", "RIDE_CANCELLATION_REASON_LIST",
            "RIDE_READ", "RIDE_HISTORY_LIST", "RIDE_ACTIVE_READ", "RIDE_CANCEL", "RIDE_ACCEPT",
            "RIDE_DRIVER_ARRIVING", "RIDE_DRIVER_ARRIVED", "RIDE_START", "RIDE_COMPLETE",
            "RIDE_SOS_ALERT", "RIDE_DRIVER_LOCATION_UPDATE", "RIDE_CASH_CONFIRM",
            // The driver asks to end a trip early; the customer's accept/decline pair is in CUSTOMER_PERMISSIONS
            "RIDE_EARLY_DROP_CREATE",
            // Help desk (Rider_AdminAPI) -- the driver's own support tickets and the chat with support
            "HELPDESK_TICKET_CREATE", "HELPDESK_TICKET_LIST", "HELPDESK_TICKET_READ",
            "HELPDESK_TICKET_MESSAGE_LIST", "HELPDESK_TICKET_MESSAGE_CREATE",
            // Rider_DispatchService -- offers + the driver's own dispatch record/KYC documents
            "DISPATCH_OFFER_ACCEPT", "DISPATCH_OFFER_DECLINE", "DISPATCH_OFFER_PENDING_LIST",
            "DISPATCH_DRIVER_CREATE", "DISPATCH_DRIVER_UPDATE", "DISPATCH_DRIVER_READ",
            "DISPATCH_DRIVER_STATUS_UPDATE", "DISPATCH_DRIVER_ACCEPTANCE_RATE_READ",
            "DISPATCH_DRIVER_DOCUMENT_UPLOAD", "DISPATCH_DRIVER_DOCUMENTS_READ",
            "DISPATCH_DRIVER_PAYOUT_ACCOUNT_READ", "DISPATCH_DRIVER_PAYOUT_ACCOUNT_UPDATE",
            // Rider_LocationService
            "LOCATION_DRIVER_PING", "LOCATION_GEOCODE_READ", "LOCATION_REVERSE_GEOCODE", "LOCATION_ROUTE_COMPUTE",
            // Rider_PaymentService -- the driver's own earnings/payouts/incentives
            "RIDER_PAYMENT_DRIVER_INCENTIVE_READ", "RIDER_PAYMENT_DRIVER_PAYOUT_LIST",
            "RIDER_PAYMENT_DRIVER_EARNINGS_READ", "RIDER_PAYMENT_RECEIPT_READ",
            // Rider_DriverEarningsService -- the driver's own earnings, trips, performance, incentives, payouts
            "DRIVER_EARNINGS_READ", "DRIVER_EARNINGS_TRIPS_TODAY_LIST", "DRIVER_EARNINGS_PAYMENT_LIST",
            "DRIVER_EARNINGS_PERFORMANCE_READ", "DRIVER_INCENTIVE_CALCULATE", "DRIVER_INCENTIVE_LIST",
            "DRIVER_INCENTIVE_WEEKLY_LIST", "DRIVER_PAYOUT_REQUEST_CREATE", "DRIVER_PAYOUT_REQUEST_LIST",
            // Rider_CustomerService -- ratings summary + support
            "RIDER_CUSTOMER_DRIVER_RATING_SUMMARY_READ", "RIDER_CUSTOMER_CUSTOMER_RATING_CREATE",
            "RIDER_CUSTOMER_SUPPORT_TICKET_CREATE", "RIDER_CUSTOMER_SUPPORT_TICKET_READ",
            // Rider_OnboardingService -- the driver's own onboarding submission
            "ONBOARDING_ACTIVE_SCHEMA_READ", "ONBOARDING_SUBMISSION_CREATE",
            "ONBOARDING_SUBMISSION_UPDATE", "ONBOARDING_SUBMISSION_SUBMIT"
    );

    public static final List<String> CUSTOMER_PERMISSIONS = List.of(
            // Bookings (monolith) -- booking, profile, wallet, IRCTC, split fare
            "BOOKINGS_CUSTOMER_ACCESS", "BOOKINGS_RIDES_ACCESS",
            "BOOKINGS_CALL_INITIATE", "BOOKINGS_CALL_DECLINE", "BOOKINGS_CALL_ANSWER", "BOOKINGS_CALL_END",
            "BOOKINGS_CHAT_SEND", "BOOKINGS_CHAT_READ", "BOOKINGS_CANCELLATION_REASON_LIST",
            "BOOKINGS_CALCULATE_FARE", "BOOKINGS_OFFER_LIST", "BOOKINGS_PROMO_VALIDATE",
            "BOOKINGS_REQUEST_RIDE", "BOOKINGS_RIDE_STATUS_READ", "BOOKINGS_RIDE_LIFECYCLE_READ",
            "BOOKINGS_DRIVER_LOCATION_READ", "BOOKINGS_NEARBY_VEHICLES_READ",
            "BOOKINGS_USER_BOOKINGS_LIST", "BOOKINGS_USER_CANCEL_RIDE", "BOOKINGS_INVOICE_READ",
            "BOOKINGS_SCHEDULE_FROM_PNR", "BOOKINGS_SCHEDULED_RIDE_LIST", "BOOKINGS_SCHEDULED_RIDE_DELETE",
            "BOOKINGS_SOS_ALERT",
            "BOOKINGS_CORPORATE_ENROLL", "BOOKINGS_CORPORATE_CUSTOMER_READ", "BOOKINGS_CORPORATE_CUSTOMER_UNENROLL",
            "BOOKINGS_CUSTOMER_PROFILE_READ", "BOOKINGS_CUSTOMER_PROFILE_UPDATE",
            "BOOKINGS_CUSTOMER_PRIVACY_PREFERENCES_UPDATE", "BOOKINGS_CUSTOMER_DELETE",
            "BOOKINGS_CUSTOMER_PROFILE_IMAGE_READ", "BOOKINGS_CUSTOMER_PROFILE_IMAGE_UPLOAD",
            "BOOKINGS_CUSTOMER_SAVED_PLACE_CREATE", "BOOKINGS_CUSTOMER_SAVED_PLACE_DELETE",
            "BOOKINGS_CUSTOMER_SEARCH_HISTORY_READ", "BOOKINGS_CUSTOMER_SEARCH_HISTORY_CREATE",
            "BOOKINGS_CUSTOMER_FEEDBACK_CREATE", "BOOKINGS_PROFILE_IMAGE_LOCAL_READ",
            "BOOKINGS_TRUSTED_CONTACT_ALERT_LIST",
            "BOOKINGS_EMERGENCY_CONTACT_READ", "BOOKINGS_EMERGENCY_CONTACT_UPDATE",
            "BOOKINGS_IRCTC_PNR_READ", "BOOKINGS_IRCTC_TRAIN_INFO_READ", "BOOKINGS_IRCTC_TRAIN_TRACK_READ",
            "BOOKINGS_IRCTC_LIVE_STATION_READ", "BOOKINGS_IRCTC_TRAIN_HISTORY_READ", "BOOKINGS_IRCTC_SEARCH_TRAINS",
            "BOOKINGS_IRCTC_AVAILABILITY_READ", "BOOKINGS_IRCTC_FARE_READ",
            "BOOKINGS_IRCTC_BOOKING_TRAINS_LIST", "BOOKINGS_IRCTC_BOOKING_TRAIN_FARE_READ",
            "BOOKINGS_IRCTC_BOOKING_TRAIN_AVAILABILITY_READ", "BOOKINGS_IRCTC_BOOKING_PNR_READ",
            "BOOKINGS_IRCTC_BOOKING_INITIATE", "BOOKINGS_IRCTC_BOOKING_PAYMENT_CONFIRM",
            "BOOKINGS_IRCTC_CUSTOMER_BOOKINGS_LIST", "BOOKINGS_IRCTC_BOOKING_READ",
            "BOOKINGS_IRCTC_BOOKING_PAYMENT_READ",
            "BOOKINGS_MAPS_SEARCH", "BOOKINGS_MAPS_ROUTE", "BOOKINGS_MAPS_REVERSE_GEOCODE",
            "BOOKINGS_USER_FCM_TOKEN_REGISTER", "BOOKINGS_USER_FCM_TOKEN_DELETE",
            "BOOKINGS_SPLIT_FARE_CREATE", "BOOKINGS_SPLIT_FARE_CONFIRM", "BOOKINGS_SPLIT_FARE_READ",
            "BOOKINGS_SPLIT_FARE_BY_RIDE_READ",
            "BOOKINGS_STATION_LIST",
            "BOOKINGS_SUPPORT_TICKET_CREATE", "BOOKINGS_SUPPORT_TICKET_LIST",
            "BOOKINGS_WALLET_CREATE_ORDER", "BOOKINGS_WALLET_CREATE_BOOKING_ORDER",
            "BOOKINGS_WALLET_VERIFY_BOOKING_PAYMENT", "BOOKINGS_WALLET_VERIFY_PAYMENT",
            "BOOKINGS_WALLET_BALANCE_READ", "BOOKINGS_WALLET_TRANSACTIONS_READ",
            // Payment (monolith gateway integration) -- pay for own rides, no refunds
            "PAYMENT_CREATE_SESSION", "PAYMENT_CHECK_STATUS", "PAYMENT_READ",
            // NMS -- in-app notifications + device tokens
            "NMS_IN_APP_ACCESS", "NMS_DEVICES_ACCESS",
            "NMS_DEVICE_FCM_TOKEN_REGISTER", "NMS_DEVICE_FCM_TOKEN_DELETE",
            "NMS_IN_APP_NOTIFICATION_LIST", "NMS_IN_APP_NOTIFICATION_UNREAD_COUNT",
            "NMS_IN_APP_NOTIFICATION_MARK_READ", "NMS_IN_APP_NOTIFICATION_MARK_ALL_READ", "NMS_IN_APP_WS_CONNECT",
            // Rider_PricingService
            "PRICING_ESTIMATE", "PRICING_QUOTE_VERIFY", "PRICING_PROMO_VALIDATE",
            // Rider_LocationService
            "LOCATION_DRIVERS_NEARBY_READ", "LOCATION_DRIVER_READ", "LOCATION_GEOCODE_READ",
            "LOCATION_GEOCODE_CREATE", "LOCATION_REVERSE_GEOCODE", "LOCATION_ROUTE_COMPUTE",
            // Rider_RideService -- customer side of the ride lifecycle
            "RIDE_CALL_INITIATE", "RIDE_CALL_DECLINE", "RIDE_CALL_ANSWER", "RIDE_CALL_END",
            "RIDE_CHAT_SEND", "RIDE_CHAT_READ", "RIDE_CANCELLATION_REASON_LIST",
            "RIDE_CREATE", "RIDE_READ", "RIDE_HISTORY_LIST", "RIDE_ACTIVE_READ", "RIDE_CANCEL",
            "RIDE_SCHEDULED_CREATE", "RIDE_SCHEDULED_LIST", "RIDE_SCHEDULED_CANCEL", "RIDE_SOS_ALERT",
            // Rider_PaymentService -- payments, receipts, wallet, split fare (no refunds)
            "RIDER_PAYMENT_CREATE", "RIDER_PAYMENT_RECORD_READ", "RIDER_PAYMENT_RECEIPT_READ",
            "RIDER_PAYMENT_SPLIT_FARE_CREATE", "RIDER_PAYMENT_SPLIT_FARE_PAY", "RIDER_PAYMENT_SPLIT_FARE_READ",
            "RIDER_PAYMENT_WALLET_BALANCE_READ", "RIDER_PAYMENT_WALLET_TOPUP", "RIDER_PAYMENT_WALLET_TOPUP_READ",
            "RIDER_PAYMENT_WALLET_TRANSACTIONS_READ",
            // Rider_WalletService -- the member's own credits balance and history (the matrimony Credits screen)
            "WALLET_SELF_READ", "WALLET_SELF_TRANSACTION_LIST", "WALLET_SELF_TRANSACTION_READ",
            "WALLET_SELF_STATEMENT_READ", "WALLET_SELF_STATEMENT_MONTH_LIST", "WALLET_SELF_STATEMENT_SUMMARY_READ",
            "WALLET_SELF_STATEMENT_EXPORT_READ",
            // Rider_CustomerService -- own profile, corporate enrolment, ratings, support
            "RIDER_CUSTOMER_CREATE", "RIDER_CUSTOMER_PROFILE_READ", "RIDER_CUSTOMER_PROFILE_UPDATE",
            "RIDER_CUSTOMER_PROFILE_DELETE", "RIDER_CUSTOMER_PRIVACY_PREFERENCES_UPDATE",
            "RIDER_CUSTOMER_PROFILE_IMAGE_UPLOAD", "RIDER_CUSTOMER_PROFILE_IMAGE_READ",
            "RIDER_CUSTOMER_SAVED_PLACES_READ", "RIDER_CUSTOMER_SAVED_PLACES_UPDATE",
            "RIDER_CUSTOMER_SEARCH_HISTORY_CREATE", "RIDER_CUSTOMER_SEARCH_HISTORY_READ",
            "RIDER_CUSTOMER_FCM_TOKEN_REGISTER", "RIDER_CUSTOMER_FCM_TOKEN_DELETE",
            "RIDER_CUSTOMER_EMERGENCY_CONTACT_UPDATE", "RIDER_CUSTOMER_INVOICE_READ",
            "RIDER_CUSTOMER_OFFER_LIST",
            "RIDER_CUSTOMER_CORPORATE_ENROLL", "RIDER_CUSTOMER_CORPORATE_CUSTOMER_READ",
            "RIDER_CUSTOMER_CORPORATE_CUSTOMER_UNENROLL",
            "RIDER_CUSTOMER_RATING_CREATE", "RIDER_CUSTOMER_DRIVER_RATING_SUMMARY_READ",
            "RIDER_CUSTOMER_RATINGS_LIST",
            "RIDER_CUSTOMER_SUPPORT_TICKET_CREATE", "RIDER_CUSTOMER_SUPPORT_TICKET_READ",
            "RIDER_CUSTOMER_SUPPORT_TICKET_LIST",
            // Early drop: the customer answers the driver's request (accept and decline are granted together)
            "RIDE_EARLY_DROP_ACCEPT_CREATE", "RIDE_EARLY_DROP_DECLINE_CREATE",
            // Live trip tracking link the customer shares
            "RIDE_SHARE_LINK_CREATE", "RIDE_SHARE_LINK_DELETE",
            // Help desk (Rider_AdminAPI) -- the customer's own support tickets and the chat with support
            "HELPDESK_TICKET_CREATE", "HELPDESK_TICKET_LIST", "HELPDESK_TICKET_READ",
            "HELPDESK_TICKET_MESSAGE_LIST", "HELPDESK_TICKET_MESSAGE_CREATE",
            // Rider_OnboardingService -- the customer's own onboarding submission
            "ONBOARDING_ACTIVE_SCHEMA_READ", "ONBOARDING_SUBMISSION_CREATE",
            "ONBOARDING_SUBMISSION_UPDATE", "ONBOARDING_SUBMISSION_SUBMIT",
            // Rider_FranchiseService -- "Ask for service here" where no franchise serves the area yet (a demand vote)
            "FRANCHISE_DEMAND_VOTE_CREATE"
    );

    // The matrimony sales agent's own area (their dashboard, referrals, onboarding fee, and adding a customer on someone's
    // behalf). The all-agents listing (MATRIMONY_AGENT_LIST) is an operations privilege and stays out. A role of this name that
    // an admin created by hand gets these merged in once (it has no defaults version yet); later changes are the admin's.
    public static final List<String> AGENT_PERMISSIONS = List.of(
            "MATRIMONY_AGENT_PROFILE_READ", "MATRIMONY_AGENT_REFERRAL_LIST",
            "MATRIMONY_AGENT_ONBOARDING_FEE_READ", "MATRIMONY_AGENT_CUSTOMER_CREATE"
    );

    public static final Map<String, List<String>> STRUCTURAL_ROLE_PERMISSIONS = Map.of(
            "DRIVER", DRIVER_PERMISSIONS,
            "CUSTOMER", CUSTOMER_PERMISSIONS,
            "AGENT", AGENT_PERMISSIONS
    );

    // Bump whenever DRIVER_PERMISSIONS/CUSTOMER_PERMISSIONS gain codes, so environments where the
    // roles already exist pick the new codes up once on next boot (see seedOrMergeStructuralRole).
    // v7: the member's own wallet (WALLET_SELF_*) reached CUSTOMER after environments had already applied v6, so their
    // CUSTOMER role lacked it and the matrimony Credits calls were refused with 403.
    // v8: early drop (RIDE_EARLY_DROP_*), trip share links (RIDE_SHARE_LINK_*) and the help desk (HELPDESK_TICKET_*).
    // v9: a customer can no longer confirm that a cash or UPI payment arrived (only the driver receives it); the two codes are
    // taken back from CUSTOMER roles that already had them (see STRUCTURAL_ROLE_REVOKED_PERMISSIONS).
    // v10: the customer's demand vote (FRANCHISE_DEMAND_VOTE_CREATE), so "Ask for service here" is not refused with 403.
    // v11: the driver rates the rider (RIDER_CUSTOMER_CUSTOMER_RATING_CREATE) and keeps a payout bank account on the
    // Dispatch profile (DISPATCH_DRIVER_PAYOUT_ACCOUNT_READ/_UPDATE). Its own number, so environments that already applied
    // v10 still pick these codes up.
    public static final int STRUCTURAL_ROLE_PERMISSIONS_VERSION = 11;

    /**
     * Codes taken away from an existing structural role when its defaults version is raised, because they were wrongly seeded
     * before. Applied once with the same version bump as the additions; a SUPER_ADMIN may grant one back by hand afterwards.
     */
    public static final Map<String, List<String>> STRUCTURAL_ROLE_REVOKED_PERMISSIONS = Map.of(
            "CUSTOMER", List.of("BOOKINGS_CONFIRM_CASH_PAYMENT", "BOOKINGS_CONFIRM_UPI_PAYMENT")
    );
    public static final String PERMISSIONS_VERSION_ATTRIBUTE = "defaultPermissionsVersion";

    /** Classpath resource holding the privilege catalogue (kept byte-identical with the gateway copy). */
    public static final String CATALOG_RESOURCE = "privilege.json";

    private BootstrapRoleConstants() {
    }
}
