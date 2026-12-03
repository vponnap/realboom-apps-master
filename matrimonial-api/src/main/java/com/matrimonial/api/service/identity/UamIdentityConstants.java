package com.matrimonial.api.service.identity;

/** Fixed values of the Rider_UAM integration: claim and role names in its access tokens, and its internal API. */
public final class UamIdentityConstants {

    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_APPLICATIONS = "apps";
    public static final String CLAIM_EMAIL = "email";
    /** The organization the session is for. */
    public static final String CLAIM_TENANT_ID = "tenantId";
    /** The franchises the person owns or works for (a list of ids); absent for a person in no franchise. */
    public static final String CLAIM_FRANCHISE_IDS = "franchiseIds";
    /** The franchises the account owns (a subset of the franchise ids); left out of the token when none. */
    public static final String CLAIM_OWNED_FRANCHISE_IDS = "ownedFranchiseIds";
    /** The franchises where the account is an active agent (a subset of the franchise ids); left out of the token when none. */
    public static final String CLAIM_AGENT_FRANCHISE_IDS = "agentFranchiseIds";
    public static final String UAM_AGENT_ROLE = "AGENT";
    public static final String UAM_ASSOCIATE_ROLE = "ASSOCIATE";
    public static final String UAM_SUPER_ADMIN_ROLE = "SUPER_ADMIN";

    // Internal UAM API (UamProvisioningClient).
    public static final String PROVISION_PATH = "/api/v1/uam/internal/application-access/provision-user";
    public static final String ISSUE_PASSWORD_PATH = "/api/v1/uam/internal/application-access/issue-temporary-password";
    public static final String TENANTS_PATH = "/api/v1/uam/internal/org/users/tenants";
    public static final String TENANTS_IDS_PARAM = "ids";
    // The franchise-code lookup moved to Rider_FranchiseService: see FranchiseIdentityConstants.
    public static final String CUSTOMER_USER_TYPE = "CUSTOMER";
    /** Resilient-caller name of the provisioning client. */
    public static final String PROVISIONING_CALLER = "uam-provisioning";

    /** UAM: whether an organization is DIRECT, FRANCHISE or HYBRID today (internal, service token). Path variable: tenant id. */
    public static final String OPERATING_MODEL_PATH = "/api/v1/uam/internal/organizations/{tenantId}/operating-model";
    public static final String OPERATING_MODEL_CALLER = "uam-operating-model";
    /** UAM's model value of an organization that runs through franchises. */
    public static final String MODEL_FRANCHISE = "FRANCHISE";
    /** UAM's model value of an organization run by franchises where they cover a place and by itself elsewhere. */
    public static final String MODEL_HYBRID = "HYBRID";

    private UamIdentityConstants() {
    }
}
