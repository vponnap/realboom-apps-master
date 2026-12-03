package com.railcab.ims.item;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.ItemStatus;
import com.railcab.ims.enums.ImsEnums.ItemType;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;
import com.railcab.ims.enums.ImsEnums.TrackingMode;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.2 {@code Item} — "Global, entity-independent definition of a stock-keeping unit."
 *
 * <p>Pure domain model — no persistence annotations; see {@code persistence.jpa.ItemEntity} /
 * {@code persistence.mongo.ItemDocument}.
 *
 * <p><b>Scope note:</b> this phase covers the item lifecycle (§6.1), four-eyes approval
 * (FR-ITM-007), the field-completeness gate (FR-ITM-006), and the movement-immutability guard
 * (FR-ITM-005). Deferred to a later phase: multiple identifiers/GTIN check digit (FR-ITM-002/003),
 * multi-UOM conversions (FR-ITM-004), per-site overrides (FR-ITM-008 — needs the ItemSite
 * concept), kits/catch-weight/substitution (FR-ITM-009/010/011), bulk upload (FR-ITM-012), and
 * search/type-ahead (FR-ITM-016, needs the platform's shared search infra).
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Item {

    private String id;

    /** Unique across the group (FR-ITM-001). Immutable once set. */
    private String sku;

    private String description;

    private ItemType itemType;

    private ItemStatus status;

    /** Immutable after first movement (FR-ITM-005). */
    private String baseUom;

    /** Immutable once stock exists for this item (FR-ITM-005). */
    private TrackingMode trackingMode;

    /** §4.2: shelf_life_days is mandatory when trackingMode includes LOT and the item is perishable. */
    private boolean perishable;

    private Integer shelfLifeDays;

    private String categoryId;

    private HazmatClass hazmatClass;

    private TemperatureBand temperatureBand;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    // ── Domain rules ─────────────────────────────────────────────────────────────────────────

    public boolean requiresLotOrSerial() {
        return trackingMode == TrackingMode.LOT || trackingMode == TrackingMode.SERIAL
                || trackingMode == TrackingMode.LOT_AND_SERIAL;
    }

    public boolean requiresLot() {
        return trackingMode == TrackingMode.LOT || trackingMode == TrackingMode.LOT_AND_SERIAL;
    }

    public boolean requiresSerial() {
        return trackingMode == TrackingMode.SERIAL || trackingMode == TrackingMode.LOT_AND_SERIAL;
    }

    /** FR-ITM-006: field-completeness gate evaluated before an item can leave PENDING_APPROVAL. */
    public java.util.List<String> gateFieldErrors() {
        java.util.List<String> errors = new java.util.ArrayList<>();
        if (description == null || description.isBlank()) {
            errors.add("description is required");
        }
        if (baseUom == null || baseUom.isBlank()) {
            errors.add("baseUom is required");
        }
        if (trackingMode == null) {
            errors.add("trackingMode is required");
        }
        if (categoryId == null || categoryId.isBlank()) {
            errors.add("categoryId is required");
        }
        if (requiresLot() && perishable && shelfLifeDays == null) {
            errors.add("shelfLifeDays is required for perishable lot-tracked items");
        }
        return errors;
    }
}
