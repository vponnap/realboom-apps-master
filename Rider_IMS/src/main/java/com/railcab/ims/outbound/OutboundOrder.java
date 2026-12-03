package com.railcab.ims.outbound;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.DemandChannel;
import com.railcab.ims.enums.ImsEnums.OutboundOrderState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.5 Picking, packing & shipping (OUT) — process: Demand → Allocate → Wave/release → Pick →
 * Pack & verify → Manifest → Despatch.
 *
 * <p><b>Scope note:</b> allocation always resolves to the first UNRESTRICTED bucket with enough
 * quantity, preferring FEFO order when the item requires lot tracking — the other five selectable
 * strategies FR-OUT-003 lists (FIFO, LIFO, nearest-bin, fewest-picks, single-lot preference) are
 * not implemented. Soft reservation (FR-OUT-002) is a state flag only — no expiring background job
 * releases it automatically. Waves (FR-OUT-005), pick-task generation modes (FR-OUT-006),
 * cartonisation (FR-OUT-009), and shipping-document generation (FR-OUT-011) are not built. SSCC
 * assignment (FR-OUT-012) is a plain generated id, not a real GS1 SSCC. Cancellation after pick
 * start (FR-OUT-015's exception path) is not built — cancellation is blocked once RELEASED.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class OutboundOrder {

    private String id;
    private DemandChannel channel;
    private String sourceRef;
    private String legalEntityId;
    private String siteId;
    private String customerRef;
    private int priority;
    private LocalDate promisedDate;

    @Builder.Default
    private OutboundOrderState state = OutboundOrderState.NEW;

    @Builder.Default
    private List<OutboundOrderLine> lines = new ArrayList<>();

    private String waveId;
    private String sscc;
    private String despatchMovementSetId;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;
}
