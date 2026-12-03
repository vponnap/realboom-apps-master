package com.matrimonial.api.domain;

/** How a consent was obtained. */
public enum ConsentMethod {
    /** A code texted to the customer's own mobile was read back. */
    OTP,
    /** A signed paper form, scanned into the document store. */
    SIGNED_FORM,
    /** The customer accepted in the app themselves. */
    IN_APP
}
