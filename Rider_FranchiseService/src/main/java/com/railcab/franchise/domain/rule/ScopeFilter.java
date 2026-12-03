package com.railcab.franchise.domain.rule;

import java.time.LocalDate;

/** Narrows a list of rules; every part is optional (null or blank means "any"). {@code activeOn} keeps the rules in force that day. */
public record ScopeFilter(ScopeLevel level, String franchiseId, String cityCode, String vertical, LocalDate activeOn) {

    public static ScopeFilter any() {
        return new ScopeFilter(null, null, null, null, null);
    }
}
