package com.railcab.ims.legalentity;

import com.railcab.ims.common.AuditInfo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.1/§4.6 {@code Entity} — "Legal entity: owns stock and holds a functional currency and a
 * fiscal calendar. Stock is always owned by exactly one entity at any instant." Named
 * {@code LegalEntity} in code (not {@code Entity}) to avoid colliding with the JPA annotation.
 *
 * <p>Pure domain model — no persistence annotations; see
 * {@code persistence.jpa.LegalEntityEntity} / {@code persistence.mongo.LegalEntityDocument}.
 *
 * <p>Scope note: the fiscal calendar / accounting-period-close machinery (§7.5, BR-005/BR-050) and
 * multi-currency valuation (§2.4, VAL module) are out of this phase; {@code functionalCurrency} is
 * carried here only because it is already part of the bucket/movement shape (§4.4) and every
 * entity needs one, but nothing yet enforces or revalues against it.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegalEntity {

    private String id;

    /** Unique code, e.g. "RC-US". */
    private String code;

    private String name;

    /** ISO 4217 functional currency code, e.g. "USD". */
    private String functionalCurrency;

    /**
     * BR-036: negative on-hand is disallowed by default per entity; where enabled it is capped
     * and reported daily. The "capped and reported daily" half is VAL-module reporting and is not
     * built yet — this flag only gates whether a post that would drive a bucket negative is
     * refused or allowed.
     */
    @Builder.Default
    private boolean allowNegativeStock = false;

    @Builder.Default
    private boolean active = true;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;
}
