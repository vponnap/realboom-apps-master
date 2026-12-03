package com.railcab.ims.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.4 {@code Movement} — "Immutable ledger row: the only writer of stock quantity." Never
 * updated or deleted (BR-001); corrections are compensating movements with {@code reversalOf} set.
 *
 * <p>Scope note: {@code unitCost} is caller-supplied and optional in this phase — automatic
 * cost-layer resolution (FIFO/LIFO/weighted-average) is the VAL module, not built yet. There is no
 * separate {@code Document} entity (§4.1 lists one); {@code documentRef} is carried as a plain
 * string until RCV/OUT/TRF/CNT/RTN each need their own document header and lifecycle.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Movement {

    /** ULID — monotonic; ordering is significant for future cost-layer consumption (§4.4). */
    private String id;

    private String movementSetId;

    private Instant postedAt;

    /** Accounting date. Must fall in an open period for its entity (BR-005) — period-close enforcement arrives with VAL. */
    private LocalDate effectiveDate;

    private MovementEndpoint source;

    private MovementEndpoint dest;

    /** Always positive, always in base UOM, decimal(18,6) (BR-003). */
    private BigDecimal quantity;

    private String reasonCode;

    private String documentRef;

    private BigDecimal unitCost;

    private String currency;

    private String actorId;

    private String deviceId;

    /** Set on a compensating row; the original is never altered (BR-001). */
    private String reversalOf;
}
