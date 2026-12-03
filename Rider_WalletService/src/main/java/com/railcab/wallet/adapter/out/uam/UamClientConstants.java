package com.railcab.wallet.adapter.out.uam;

import java.time.Duration;

/** Paths and fixed values of the Rider_UAM user directory client. */
public final class UamClientConstants {

    private UamClientConstants() {
    }

    /** Name of the downstream in resilience metrics and exceptions. */
    public static final String DOWNSTREAM = "uam-directory";
    /** Batch lookup by id (omits unknown ids). */
    public static final String BATCH_PATH = "/api/v1/uam/users/batch";
    public static final String IDS_PARAM = "ids";
    /** Lookup by phone (success with a null payload on a miss). */
    public static final String BY_PHONE_PATH = "/api/v1/uam/users/by-phone/{phone}";
    /** Paged user search (free text across username/email/phone/name). */
    public static final String SEARCH_PATH = "/api/v1/uam/users";
    public static final String SEARCH_PARAM = "search";
    public static final String SIZE_PARAM = "size";
    /** Application codes a user may use. */
    public static final String EFFECTIVE_APPS_PATH = "/api/v1/uam/application-access/users/{userId}/effective";
    /** The people who report directly to a user in an organization (internal, service token). */
    public static final String TEAM_PATH = "/api/v1/uam/internal/org/users/{userId}/team";
    /** Everyone below a user at any depth, with who they report to (internal, service token). */
    public static final String TEAM_TREE_PATH = "/api/v1/uam/internal/org/users/{userId}/team-tree";
    /** The applications registered in UAM. */
    public static final String APPLICATIONS_PATH = "/api/v1/uam/applications";
    public static final int APPLICATIONS_PAGE_SIZE = 200;
    public static final String APP_CODE = "code";
    public static final String APP_NAME = "name";
    public static final String APP_ACTIVE = "active";
    /** Which of some accounts are active members of an organization (internal, service token). */
    public static final String ACTIVE_MEMBERS_PATH = "/api/v1/uam/internal/org/members/active";
    public static final String IDS_QUERY = "ids";
    /** Every department of an organization with its head (internal, service token). */
    public static final String DEPARTMENT_HEADS_PATH = "/api/v1/uam/internal/org/department-heads";
    public static final String UNIT_ID = "unitId";
    public static final String UNIT_CODE = "unitCode";
    public static final String UNIT_NAME = "unitName";
    public static final String HEAD_USER_ID = "headUserId";
    public static final String HEAD_NAME = "headName";
    public static final String MANAGER_USER_ID = "managerUserId";
    public static final String TENANT_PARAM = "tenantId";
    public static final String USER_ID = "userId";
    public static final String FULL_NAME = "fullName";
    /** Subject of the short-lived token this service presents to UAM (no role claims). */
    public static final String TOKEN_SUBJECT = "wallet-service";
    /** Claim that names the organization a request works in (the identity service reads it from the token). */
    public static final String TENANT_CLAIM = "tenantId";
    public static final Duration TOKEN_TTL = Duration.ofMinutes(2);
    public static final String AUTHORIZATION = "Authorization";
    public static final String BEARER = "Bearer ";
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    // response fields
    public static final String RESPONSE_OBJECT = "responseObject";
    public static final String CONTENT = "content";
    public static final String ID = "id";
    public static final String DISPLAY_NAME = "displayName";
    public static final String USER_NAME = "userName";
    public static final String EMAIL = "email";
    public static final String PHONE = "phoneNumber";
    public static final String PHONE_NUMBER = "number";
    public static final String APPLICATION_CODES = "applicationCodes";
    public static final String EMAIL_MARK = "@";
    /** Visible trailing digits of a masked phone. */
    public static final int PHONE_VISIBLE = 4;
    public static final String MASK = "*";
}
