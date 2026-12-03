package com.rider.onboardingservice.integration.dms;

/** Fixed wire values of the Rider_DMS client. */
public final class DmsConstants {

    /** DMS role of an applicant acting as its own submission (uploads). */
    public static final String APPLICANT_ROLE = "APPLICANT";
    /** Privileged DMS role used for admin reads. */
    public static final String INTERNAL_ROLE = "INTERNAL_SERVICE";

    /** Caller identity headers read by DMS. */
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLE_HEADER = "X-User-Role";
    /** The organization of the acting caller; Rider_DMS files an upload under it and refuses a user upload without one. */
    public static final String TENANT_ID_HEADER = "X-Tenant-Id";

    /** Multipart part names of DMS's upload endpoint ({@code POST /documents}). */
    public static final String CATEGORY_PART = "category";
    public static final String OWNER_ID_PART = "ownerId";
    public static final String FILE_PART = "file";
    /** Optional: the document type whose rule the file must satisfy; its category must equal {@link #CATEGORY_PART}. */
    public static final String DOCUMENT_TYPE_PART = "documentType";

    /** Categories of DMS's prebuilt document types (created for every organization). */
    public static final String DRIVER_DOCUMENTS_CATEGORY = "driver-documents";
    public static final String CUSTOMER_DOCUMENTS_CATEGORY = "customer-documents";

    /** Codes of DMS's prebuilt document types named by the default onboarding forms. */
    public static final String TYPE_DRIVER_AADHAAR = "DRIVER_AADHAAR";
    public static final String TYPE_DRIVING_LICENCE = "DRIVING_LICENCE";
    public static final String TYPE_VEHICLE_RC = "VEHICLE_RC";
    public static final String TYPE_VEHICLE_INSURANCE = "VEHICLE_INSURANCE";
    public static final String TYPE_DRIVER_PHOTO = "DRIVER_PHOTO";
    public static final String TYPE_DRIVER_BANK_PROOF = "DRIVER_BANK_PROOF";
    public static final String TYPE_CUSTOMER_PHOTO = "CUSTOMER_PHOTO";

    private DmsConstants() {
    }
}
