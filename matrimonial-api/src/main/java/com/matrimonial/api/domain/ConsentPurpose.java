package com.matrimonial.api.domain;

/** What a customer agreed to. Codes are stored and queried, so they are never renamed. */
public enum ConsentPurpose {
    /** The profile may be created and held on the customer's behalf. */
    PROFILE_CREATE,
    /** The profile may be published to other customers. */
    PROFILE_PUBLISH,
    /** Other customers may be introduced to this customer through the managing agent. */
    CONTACT_VIA_AGENT,
    /** The customer's story may be published as a success story. */
    SUCCESS_STORY
}
