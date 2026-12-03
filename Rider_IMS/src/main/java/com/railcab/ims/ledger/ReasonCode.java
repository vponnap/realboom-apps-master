package com.railcab.ims.ledger;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.6 reference data: "Reason codes — per entity. Each maps to a GL account and an audit
 * category; some require signature or approval." The GL-account mapping and signature/approval
 * gating are Finance/SEC-module concerns not built yet; this phase only uses reason codes to
 * classify why a movement was posted.
 *
 * <p>Unlike the primary ledger aggregates, this is a small, low-churn lookup table — one JPA
 * adapter only, not swappable via {@code railcab.ims.persistence.type} (same trim UAM applies to
 * its OTP challenge store).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReasonCode {
    private String code;
    private String description;
    private boolean active;
}
