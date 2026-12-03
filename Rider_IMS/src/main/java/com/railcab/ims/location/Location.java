package com.railcab.ims.location;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationStatus;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.3 {@code Location} — "Node in the storage hierarchy; bin at the leaf", up to six levels deep
 * (FR-LOC-001), self-referencing tree.
 *
 * <p><b>Modeling simplification for this phase:</b> the FSD lists {@code Site} as a separate
 * entity (§4.1) with its own fields (timezone, etc.). Here the root node of a location tree
 * ({@code parentId == null}, {@code level == SITE}) plays that role directly — {@code timezone}
 * and {@code owningEntityId} are only meaningful on that root row. This avoids a whole extra
 * aggregate (and its dual persistence adapters) for what would otherwise duplicate most of
 * Location's own fields; revisit if a site ever needs data a location row can't hold. Every row,
 * root included, denormalizes {@code siteId} = the id of its own root ancestor, which is what
 * makes "unique within site" (FR-LOC-001/FR-LOC-002) a flat index instead of a recursive walk.
 *
 * <p>Pure domain model — no persistence annotations; see
 * {@code persistence.jpa.LocationEntity} / {@code persistence.mongo.LocationDocument}.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Location {

    private String id;

    /** Id of this tree's root ancestor; equals {@code id} for the root (site) row itself. */
    private String siteId;

    /** Null only for the root (site) row. */
    private String parentId;

    /** Unique within {@code siteId}. Human-readable, printed on the bin label. */
    private String code;

    private String name;

    private LocationLevel level;

    private LocationType locationType;

    /** Travel order within the zone; drives pick-path sorting (FR-LOC-006). Null = unsequenced. */
    private Integer pickSequence;

    /** Hard limit (BR-031). Null = unconstrained. */
    private BigDecimal capacityWeight;

    /** Soft limit, warn + confirm (BR-031). Null = unconstrained. */
    private BigDecimal capacityVolume;

    @Builder.Default
    private MixingRule mixingRule = MixingRule.ANY;

    /** Null = no temperature capability declared; only an item with no temperature requirement may be stored here. */
    private TemperatureBand temperatureBand;

    @Builder.Default
    private Set<HazmatClass> hazmatAllowed = new HashSet<>();

    @Builder.Default
    private boolean pickable = true;

    @Builder.Default
    private boolean countable = true;

    @Builder.Default
    private LocationStatus status = LocationStatus.ACTIVE;

    /** Set for bonded/single-entity areas; null means shared. Meaningful mainly on the site root. */
    private String owningEntityId;

    /** IANA timezone id, e.g. "America/Chicago" — meaningful only on the site (root) row. */
    private String timezone;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    // ── Domain rules (BR-030…BR-035) — pure, no I/O. Callers (future RCV/OUT putaway use cases)
    // fetch current occupancy separately and pass it in here. ──────────────────────────────────

    public boolean isSiteRoot() {
        return parentId == null;
    }

    /** BR-030: item's temperature band must be satisfied by the destination location's capability. No override. */
    public boolean acceptsTemperature(TemperatureBand itemBand) {
        if (itemBand == null) {
            return true;
        }
        return itemBand.equals(temperatureBand);
    }

    /** BR-033: incompatible hazard classes may not share a location. NONE is always accepted. */
    public boolean acceptsHazmat(HazmatClass itemHazmat) {
        if (itemHazmat == null || itemHazmat == HazmatClass.NONE) {
            return true;
        }
        return hazmatAllowed.contains(itemHazmat);
    }

    /** BR-031: weight is a hard limit; volume is soft (caller decides whether to honor an override). */
    public CapacityCheck checkCapacity(BigDecimal currentWeight, BigDecimal currentVolume,
            BigDecimal addWeight, BigDecimal addVolume) {
        boolean weightExceeded = capacityWeight != null
                && safeAdd(currentWeight, addWeight).compareTo(capacityWeight) > 0;
        boolean volumeExceeded = capacityVolume != null
                && safeAdd(currentVolume, addVolume).compareTo(capacityVolume) > 0;
        return new CapacityCheck(weightExceeded, volumeExceeded);
    }

    /** BR-032: mixing rules enforced at putaway and at any subsequent internal move. */
    public boolean acceptsMixing(boolean hasExistingStock, String existingItemId, String existingLot,
            String candidateItemId, String candidateLot) {
        if (!hasExistingStock || mixingRule == MixingRule.ANY) {
            return true;
        }
        boolean sameItem = existingItemId != null && existingItemId.equals(candidateItemId);
        boolean sameLot = existingLot != null && existingLot.equals(candidateLot);
        return switch (mixingRule) {
            case SINGLE_ITEM -> sameItem;
            case SINGLE_LOT -> sameLot;
            case SINGLE_ITEM_AND_LOT -> sameItem && sameLot;
            case ANY -> true;
        };
    }

    /** §4.3: "Blocked locations reject inbound movement." Only ACTIVE locations accept stock in. */
    public boolean acceptsInbound() {
        return status == LocationStatus.ACTIVE;
    }

    private static BigDecimal safeAdd(BigDecimal current, BigDecimal add) {
        BigDecimal base = current == null ? BigDecimal.ZERO : current;
        BigDecimal delta = add == null ? BigDecimal.ZERO : add;
        return base.add(delta);
    }

    public record CapacityCheck(boolean weightExceeded, boolean volumeExceeded) {
        public boolean isHardBlocked() {
            return weightExceeded;
        }
    }
}
