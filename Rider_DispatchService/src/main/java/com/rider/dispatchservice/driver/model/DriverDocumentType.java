package com.rider.dispatchservice.driver.model;

/**
 * KYC document types a driver can upload. DMS itself is a general-purpose document store —
 * it has no notion of "driver KYC" — so each value here doubles as the DMS "category" the
 * document is stored/filtered under (DocumentController's {@code category} param). Listing
 * "all documents for a driver" therefore means asking DMS once per category and merging the
 * results, since DMS's list endpoint filters by exactly one category + ownerId at a time.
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
