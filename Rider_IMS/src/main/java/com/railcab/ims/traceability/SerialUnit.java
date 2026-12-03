package com.railcab.ims.traceability;

import java.time.LocalDate;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.SerialUnitState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.5 {@code SerialUnit} — "An individually identified physical unit." {@code serialNumber} is
 * globally unique per item and, per the glossary, "never reused" — enforced by keeping a row for
 * every serial ever seen (terminal {@code SCRAPPED} state, never deleted) plus a DB unique
 * constraint on the serial number (BR-006).
 *
 * <p>§6.4 state machine, transitions guarded by {@link #nextState}; unlisted transitions are
 * invalid (§6 convention). Wired into the ledger via {@code ledger.TrackingPort} — RCV/OUT/TRF/RTN
 * (not yet built) will drive most of these transitions in practice.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class SerialUnit {

    private String serialNumber;
    private String itemId;
    private String lotId;
    private SerialUnitState state;
    private String currentBucketKey;
    private LocalDate warrantyStart;
    private String customerRef;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    public enum Trigger {
        RECEIPT, HARD_ALLOCATION, DE_ALLOCATION, DESPATCH, TRANSFER_DESPATCH, TRANSFER_RECEIPT, RMA_RECEIPT,
        RESTOCK_DISPOSITION, SCRAP
    }

    /** §6.4: returns the resulting state, or throws via the caller if the (state, trigger) pair isn't listed. */
    public static SerialUnitState nextState(SerialUnitState from, Trigger trigger) {
        return switch (trigger) {
            case RECEIPT -> from == null ? SerialUnitState.IN_STOCK : null;
            case HARD_ALLOCATION -> from == SerialUnitState.IN_STOCK ? SerialUnitState.ALLOCATED : null;
            case DE_ALLOCATION -> from == SerialUnitState.ALLOCATED ? SerialUnitState.IN_STOCK : null;
            case DESPATCH -> from == SerialUnitState.ALLOCATED ? SerialUnitState.SHIPPED : null;
            case TRANSFER_DESPATCH -> from == SerialUnitState.IN_STOCK ? SerialUnitState.IN_TRANSIT : null;
            case TRANSFER_RECEIPT -> from == SerialUnitState.IN_TRANSIT ? SerialUnitState.IN_STOCK : null;
            case RMA_RECEIPT -> from == SerialUnitState.SHIPPED ? SerialUnitState.RETURNED : null;
            case RESTOCK_DISPOSITION -> from == SerialUnitState.RETURNED ? SerialUnitState.IN_STOCK : null;
            case SCRAP -> from != SerialUnitState.SCRAPPED ? SerialUnitState.SCRAPPED : null;
        };
    }
}
