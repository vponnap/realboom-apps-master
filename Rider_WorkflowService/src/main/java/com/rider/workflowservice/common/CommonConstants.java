package com.rider.workflowservice.common;

/**
 * Fixed values shared by more than one feature of the workflow service: wire header and token-claim names, role
 * codes, and the process-variable names every workflow instance carries. Feature-only values stay in that feature's
 * own constants class.
 */
public final class CommonConstants {

    // ── HTTP headers ──────────────────────────────────────────────────────────────────────────
    /** Scheme prefix of a bearer token in the {@code Authorization} header. */
    public static final String BEARER_PREFIX = "Bearer ";
    /** Header carrying the shared service-to-service credential. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Header an outbound write carries so the receiver can de-duplicate a retried delivery. */
    public static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    /** Response header carrying the total row count of a paged list. */
    public static final String TOTAL_COUNT_HEADER = "X-Total-Count";

    // ── JWT claims ────────────────────────────────────────────────────────────────────────────
    /** Claim holding the caller's single (first) role. */
    public static final String ROLE_CLAIM = "role";
    /** Claim holding the caller's full list of roles. */
    public static final String ROLES_CLAIM = "roles";
    /** Claim holding the session's organization. */
    public static final String TENANT_CLAIM = "tenantId";
    /** Subject of the service tokens this service mints for its own outbound calls. */
    public static final String SERVICE_SUBJECT = "rider-workflow-service";

    // ── Role codes ────────────────────────────────────────────────────────────────────────────
    /** Role of a backend service acting on its own behalf. */
    public static final String SERVICE_ROLE = "SERVICE";
    /** Applicant-side role: customer. */
    public static final String CUSTOMER_ROLE = "CUSTOMER";
    /** Applicant-side role: driver. */
    public static final String DRIVER_ROLE = "DRIVER";
    /** Applicant-side role: vendor. */
    public static final String VENDOR_ROLE = "VENDOR";
    /** Platform super-administrator role. */
    public static final String SUPER_ADMIN_ROLE = "SUPER_ADMIN";

    // ── Downstream names ──────────────────────────────────────────────────────────────────────
    /** Name of the UAM downstream, used for its resilient caller and outage errors. */
    public static final String UAM_DOWNSTREAM = "uam";

    // ── Process variables ─────────────────────────────────────────────────────────────────────
    /** Process variable: the decision a step was completed with (e.g. APPROVED, REJECTED). */
    public static final String VAR_DECISION = "decision";
    /** Process variable: free-text reason given with a decision. */
    public static final String VAR_REASON = "reason";
    /** Process variable: business reference of the instance (e.g. a change request id). */
    public static final String VAR_REFERENCE = "reference";
    /** Process variable: type of the subject the instance is about. */
    public static final String VAR_SUBJECT_TYPE = "subjectType";
    /** Process variable: id of the subject the instance is about. */
    public static final String VAR_SUBJECT_ID = "subjectId";

    // ── Hashing ───────────────────────────────────────────────────────────────────────────────
    /** Digest algorithm used for content hashes. */
    public static final String SHA_256 = "SHA-256";

    private CommonConstants() {
    }
}
