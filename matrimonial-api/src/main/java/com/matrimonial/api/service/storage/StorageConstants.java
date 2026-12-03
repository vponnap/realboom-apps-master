package com.matrimonial.api.service.storage;

import java.util.Map;

/** Fixed values of the Rider_DMS integration and of file storage. Per-environment values live in {@code DmsProperties}. */
public final class StorageConstants {

    // Rider_DMS wire: path, identity headers and the role this service acts as.
    public static final String DOCUMENTS_PATH = "/api/v1/dms/documents";
    public static final String METADATA_PATH_SUFFIX = "/metadata/{id}";
    public static final String USER_HEADER = "X-User-Id";
    public static final String ROLE_HEADER = "X-User-Role";
    public static final String INTERNAL_ROLE = "INTERNAL_SERVICE";

    // Multipart field names of a DMS upload (Rider_DMS DocumentController).
    public static final String FILE_PART = "file";
    public static final String CATEGORY_PART = "category";
    public static final String OWNER_ID_PART = "ownerId";
    /** The optional multipart field that names a DMS document type. */
    public static final String DOCUMENT_TYPE_PART = "documentType";

    /** Resilient-caller names (they name the circuit breakers and bulkheads in metrics). */
    public static final String DMS_CALLER = "dms";
    public static final String DMS_UPLOAD_CALLER = "dms-upload";
    /** Uploads are not idempotent, so they get exactly one attempt. */
    public static final int UPLOAD_MAX_ATTEMPTS = 1;

    /** Longest DMS message passed on to the caller. */
    public static final int MAX_DMS_MESSAGE_LENGTH = 300;
    public static final String DEFAULT_REJECTION_MESSAGE = "The document store did not accept this file.";

    // DMS scan statuses under which a stored file may be adopted.
    public static final String SCAN_CLEAN = "CLEAN";
    public static final String SCAN_SKIPPED = "SKIPPED";

    /** File extension by content type for stored files; anything else is {@link #DEFAULT_EXTENSION}. */
    public static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", ".jpg", "image/png", ".png", "image/webp", ".webp", "application/pdf", ".pdf");
    public static final String DEFAULT_EXTENSION = ".bin";
    public static final String IMAGE_CONTENT_TYPE_PREFIX = "image/";
    /** Base name of an uploaded file; the extension follows from the content type. */
    public static final String UPLOAD_FILE_BASE_NAME = "file";
    /** Batch size of the legacy media migration. */
    public static final int LEGACY_MIGRATION_BATCH = 100;
    /** The migration stops once this many batches' worth of records have been skipped. */
    public static final int LEGACY_MIGRATION_MAX_SKIPPED_BATCHES = 50;

    // Photo blurring: content type and format of the blurred copy, sample grid and placeholder size in pixels.
    public static final String BLURRED_CONTENT_TYPE = "image/jpeg";
    public static final String BLURRED_IMAGE_FORMAT = "jpg";
    public static final int BLUR_SAMPLE_SIZE = 12;
    public static final int BLUR_PLACEHOLDER_SIZE = 400;

    /** Recorded as the verifier of a photo adopted from onboarding. */
    public static final String ADOPTED_VERIFIER = "onboarding";

    private StorageConstants() {
    }
}
