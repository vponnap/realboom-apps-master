package com.rider.customerservice.admin;

import com.rider.customerservice.security.SecurityConstants;


/** Fixed values of the browser-facing customer administration feature. */
public final class AdminCustomerConstants {

    private AdminCustomerConstants() {
    }

    /** Base path of the gateway-reachable admin API (privilege-checked at the gateway). */
    public static final String ADMIN_CUSTOMERS_PATH = "/api/v1/customer/admin/customers";
    public static final String BLOCK_SUBPATH = "/{customerId}/block";
    public static final String UNBLOCK_SUBPATH = "/{customerId}/unblock";
    public static final String STATS_SUBPATH = "/stats";

    /** Documented path templates reported on audit events (never the concrete id). */
    public static final String BLOCK_AUDIT_PATH = ADMIN_CUSTOMERS_PATH + BLOCK_SUBPATH;
    public static final String UNBLOCK_AUDIT_PATH = ADMIN_CUSTOMERS_PATH + UNBLOCK_SUBPATH;

    public static final int DEFAULT_PAGE_SIZE = 20;
    /** Months of sign-up history in the statistics when the caller does not say (the service caps the maximum). */
    public static final int DEFAULT_STATS_MONTHS = 6;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_REASON_LENGTH = 1000;
    public static final int MAX_SEARCH_LENGTH = 100;
    /** Most months of sign-up history the statistics will return. */
    public static final int MAX_STATS_MONTHS = 36;
    /** Most driver ids accepted by one internal rating-summary request. */
    public static final int MAX_DRIVER_IDS = 500;
    /** Longest admin user id accepted on the internal moderation requests. */
    public static final int MAX_ADMIN_USER_ID_LENGTH = 255;
    /** Status filter value meaning "no status filter". */
    public static final String STATUS_FILTER_ALL = "ALL";

    /** Base paths of the internal (service-token) admin API used by Rider_AdminService. */
    public static final String INTERNAL_ADMIN_CUSTOMERS_PATH = "/api/v1/internal/admin/customers";
    public static final String INTERNAL_ADMIN_RATINGS_PATH = "/api/v1/internal/admin/ratings";

    public static final String FORBIDDEN_ROLE_MESSAGE = "Customer administration is restricted to staff accounts.";

    /** Roles of end users; their tokens must never operate admin endpoints even if the gateway let one through. */
    public static final String ROLE_CUSTOMER = SecurityConstants.ROLE_CUSTOMER;
    public static final String ROLE_DRIVER = SecurityConstants.ROLE_DRIVER;

    /** Domain audit event vocabulary. */
    public static final String ACTION_BLOCK = "CUSTOMER_BLOCK";
    public static final String ACTION_UNBLOCK = "CUSTOMER_UNBLOCK";
    public static final String SOURCE_SERVICE = "rider-customer";
    public static final String AUDIT_MODULE = "ADMINISTRATION";
    public static final String AUDIT_USER_TYPE_STAFF = "STAFF";
    public static final String AUDIT_APP_CHANNEL = "ADMIN_WEB";
    public static final String AUDIT_EVENT_TYPE_DOMAIN = "DOMAIN";
    public static final String AUDIT_OUTCOME_SUCCESS = "SUCCESS";
    public static final String HTTP_POST = "POST";
    public static final int HTTP_OK = 200;
}
