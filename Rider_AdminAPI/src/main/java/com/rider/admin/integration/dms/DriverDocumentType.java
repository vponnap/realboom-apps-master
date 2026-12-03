package com.rider.admin.integration.dms;

/**
 * KYC document types a driver can have stored in DMS. DMS itself is a general-purpose
 * document store — it has no notion of "driver KYC" — so each value here doubles as the DMS
 * "category" the document is stored/filtered under. Listing "all documents for a driver"
 * therefore means asking DMS once per category and merging the results, since DMS's list
 * endpoint filters by exactly one category + ownerId at a time.
 *
 * IMPORTANT: these category strings ({@code driver-license}, {@code driver-rc},
 * {@code driver-insurance}, {@code driver-profile_photo}) must exactly match the categories
 * Rider_DispatchService's driver onboarding writes with (see its own
 * {@code com.rider.dispatchservice.driver.model.DriverDocumentType}, copied verbatim here),
 * since DMS filters by exact category string.
 */
public enum DriverDocumentType {
    LICENSE,
    RC,
    INSURANCE,
    PROFILE_PHOTO;

    public String dmsCategory() {
        return "driver-" + name().toLowerCase();
    }
}
