package com.matrimonial.api.service.agent;

import java.util.Set;

/** Limits of the files an agent uploads for a customer. */
public final class AgentCustomerMediaConstants {

    /** Content types accepted for a horoscope: a scan or photo, or a PDF. */
    public static final Set<String> HOROSCOPE_CONTENT_TYPES = Set.of("application/pdf", "image/jpeg", "image/png");

    private AgentCustomerMediaConstants() {
    }
}
