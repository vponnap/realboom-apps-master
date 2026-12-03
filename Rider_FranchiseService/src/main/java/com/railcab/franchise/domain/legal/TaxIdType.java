package com.railcab.franchise.domain.legal;

import java.util.regex.Pattern;

/**
 * A kind of tax or registration id, with the country it belongs to and the pattern a normalised value must match. The country is
 * informational (the web app shows it); it does not have to equal the profile's registration country. {@link #TAX_ID} is the
 * generic id of any country.
 */
public enum TaxIdType {
    PAN("IN", LegalProfileConstants.PAN_PATTERN),
    GSTIN("IN", LegalProfileConstants.GSTIN_PATTERN),
    TAN("IN", LegalProfileConstants.TAN_PATTERN),
    TRN("AE", LegalProfileConstants.TRN_PATTERN),
    VAT_SA("SA", LegalProfileConstants.VAT_SA_PATTERN),
    VAT_GB("GB", LegalProfileConstants.VAT_GB_PATTERN),
    CRN_GB("GB", LegalProfileConstants.CRN_GB_PATTERN),
    EIN("US", LegalProfileConstants.EIN_PATTERN),
    TAX_ID(null, LegalProfileConstants.TAX_ID_PATTERN);

    private final String country;
    private final Pattern pattern;

    TaxIdType(String country, String pattern) {
        this.country = country;
        this.pattern = Pattern.compile(pattern);
    }

    /** ISO 3166 alpha-2 country of the id, or null for one that belongs to no particular country. */
    public String country() {
        return country;
    }

    /** True when the (already normalised) value has this type's shape. */
    public boolean accepts(String value) {
        return value != null && pattern.matcher(value).matches();
    }
}
