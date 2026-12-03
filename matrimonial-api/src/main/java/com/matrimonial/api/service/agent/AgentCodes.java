package com.matrimonial.api.service.agent;

import com.matrimonial.api.domain.User;

/**
 * An agent's referral code is derived from their user id rather than stored, so agents need no extra column on both
 * persistence backends. Ten trailing characters of the id (the random/counter part of both a Mongo ObjectId and a UUID)
 * with an "AG" prefix keeps it short enough to read out over a phone call and distinguishable from a customer's
 * 8-character profile code.
 */
public final class AgentCodes {

    private static final String PREFIX = "AG";
    private static final int SUFFIX_LENGTH = 10;

    private AgentCodes() {
    }

    public static String codeFor(User agent) {
        String compact = agent.getId().replace("-", "").toUpperCase();
        String suffix = compact.length() > SUFFIX_LENGTH ? compact.substring(compact.length() - SUFFIX_LENGTH) : compact;
        return PREFIX + suffix;
    }
}
