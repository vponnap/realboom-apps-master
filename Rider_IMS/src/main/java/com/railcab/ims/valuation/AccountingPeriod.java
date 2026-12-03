package com.railcab.ims.valuation;

import java.time.LocalDate;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.PeriodStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §7.5 BR-050/BR-005: "No posting into a hard-closed period, by any role or interface, including
 * reversals and integrations" / "A movement must have an effective date inside an open period for
 * its entity." A soft close permits postings only by the Finance role (§12.1 SOX-05) — this phase
 * doesn't model role-scoped exceptions yet (SEC not built), so a soft-closed period behaves like a
 * hard-closed one here: it blocks every poster. Revisit once SEC ships.
 *
 * <p>Absence of any period record covering a date is treated as OPEN (§9.4's 423 "locked" only
 * fires for a period explicitly closed) — entities don't have to pre-declare every period before
 * the ledger becomes usable.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class AccountingPeriod {
    private String id;
    private String legalEntityId;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    @Builder.Default
    private PeriodStatus status = PeriodStatus.OPEN;
    @Builder.Default
    private int version = 0;
    private AuditInfo audit;

    public boolean covers(LocalDate date) {
        return !date.isBefore(periodStart) && !date.isAfter(periodEnd);
    }

    public boolean blocksPosting() {
        return status != PeriodStatus.OPEN;
    }
}
