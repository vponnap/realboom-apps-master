package com.railcab.franchise.domain.legal;

import java.util.Map;
import java.util.Set;

/**
 * Fixed values of a franchise's legal profile: limits, value patterns and the message keys the web app translates. The same rules
 * hold for an organization's legal profile in Rider_UAM, so one shared web component edits both.
 */
public final class LegalProfileConstants {

    // --- Limits -----------------------------------------------------------------------------------------------------------
    public static final int MAX_LEGAL_NAME = 200;
    public static final int MAX_TRADING_NAME = 200;
    public static final int MAX_REGISTRATION_NUMBER = 50;
    public static final int MAX_TAX_IDS = 10;
    public static final int MAX_ADDRESS_LINE = 200;
    public static final int MAX_CITY = 100;
    public static final int MAX_REGION = 100;
    public static final int MAX_POSTAL_CODE = 12;

    // --- Patterns (applied after normalisation) -----------------------------------------------------------------------------
    public static final String REGISTRATION_NUMBER_PATTERN = "^[A-Za-z0-9][A-Za-z0-9 ./-]*$";

    public static final String PAN_PATTERN = "^[A-Z]{5}[0-9]{4}[A-Z]$";
    public static final String GSTIN_PATTERN = "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$";
    public static final String TAN_PATTERN = "^[A-Z]{4}[0-9]{5}[A-Z]$";
    public static final String TRN_PATTERN = "^[0-9]{15}$";
    public static final String VAT_SA_PATTERN = "^3[0-9]{13}3$";
    public static final String VAT_GB_PATTERN = "^(GB)?([0-9]{9}|[0-9]{12}|GD[0-9]{3}|HA[0-9]{3})$";
    public static final String CRN_GB_PATTERN = "^([0-9]{8}|[A-Z]{2}[0-9]{6})$";
    public static final String EIN_PATTERN = "^[0-9]{2}-?[0-9]{7}$";
    public static final String TAX_ID_PATTERN = "^[A-Z0-9][A-Z0-9./-]{2,39}$";

    public static final String POSTAL_IN_PATTERN = "^[1-9][0-9]{5}$";
    public static final String POSTAL_ZIP_PATTERN = "^[0-9]{5}(-[0-9]{4})?$";
    public static final String POSTAL_GB_PATTERN = "^[A-Z]{1,2}[0-9][A-Z0-9]? ?[0-9][A-Z]{2}$";
    /** Postal code of a country without its own rule: optional, and when given it must look like this. */
    public static final String POSTAL_GENERIC_PATTERN = "^[A-Z0-9][A-Z0-9 -]{1,11}$";

    /** Countries whose postal code is required, with the pattern it must match. */
    public static final Map<String, String> POSTAL_REQUIRED_BY_COUNTRY = Map.of(
            "IN", POSTAL_IN_PATTERN,
            "US", POSTAL_ZIP_PATTERN,
            "SA", POSTAL_ZIP_PATTERN,
            "GB", POSTAL_GB_PATTERN);

    /** Countries that have no postal codes: the field must stay empty. */
    public static final Set<String> NO_POSTAL_CODE_COUNTRIES = Set.of("AE", "QA", "HK");

    /** Countries whose addresses need a region (state). */
    public static final Set<String> REGION_REQUIRED_COUNTRIES = Set.of("IN", "US");

    /** Whitespace removed from a tax id value. */
    public static final String WHITESPACE_PATTERN = "\\s+";

    // --- Message keys (sent as the error message; the web app translates them) ---------------------------------------------
    public static final String INVALID_ENTITY_TYPE = "legalProfile.invalidEntityType";
    public static final String INVALID_COUNTRY = "legalProfile.invalidCountry";
    public static final String TOO_LONG = "legalProfile.tooLong";
    public static final String INVALID_REGISTRATION_NUMBER = "legalProfile.invalidRegistrationNumber";
    public static final String INVALID_TAX_TYPE = "legalProfile.invalidTaxType";
    public static final String DUPLICATE_TAX_TYPE = "legalProfile.duplicateTaxType";
    public static final String INVALID_TAX_ID = "legalProfile.invalidTaxId";
    public static final String TOO_MANY_TAX_IDS = "legalProfile.tooManyTaxIds";
    public static final String INVALID_ADDRESS_KIND = "legalProfile.invalidAddressKind";
    public static final String DUPLICATE_ADDRESS_KIND = "legalProfile.duplicateAddressKind";
    public static final String ADDRESS_REQUIRED = "legalProfile.addressRequired";
    public static final String INVALID_POSTAL_CODE = "legalProfile.invalidPostalCode";
    public static final String STALE_VERSION = "legalProfile.staleVersion";

    // --- Field names used in validation errors -----------------------------------------------------------------------------
    public static final String FIELD_ENTITY_TYPE = "entityType";
    public static final String FIELD_LEGAL_NAME = "legalName";
    public static final String FIELD_TRADING_NAME = "tradingName";
    public static final String FIELD_REGISTRATION_NUMBER = "registrationNumber";
    public static final String FIELD_REGISTRATION_COUNTRY = "registrationCountry";
    public static final String FIELD_TAX_IDS = "taxIds";
    public static final String FIELD_ADDRESSES = "addresses";

    /** The version a profile has after its first save. */
    public static final long FIRST_VERSION = 1L;

    // --- Audit ---------------------------------------------------------------------------------------------------------------
    public static final String AUDIT_SUBJECT = "FRANCHISE_LEGAL_PROFILE";
    public static final String AUDIT_CREATED = "FRANCHISE_LEGAL_PROFILE_CREATED";
    public static final String AUDIT_UPDATED = "FRANCHISE_LEGAL_PROFILE_UPDATED";

    /** Message of a franchise that the caller may not see (missing, another organization's, or not the owner's). */
    public static final String FRANCHISE_NOT_FOUND = "Franchise not found: ";

    private LegalProfileConstants() {
    }
}
