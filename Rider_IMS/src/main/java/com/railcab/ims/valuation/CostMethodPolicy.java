package com.railcab.ims.valuation;

import java.util.HashMap;
import java.util.Map;

import com.railcab.ims.enums.ImsEnums.CostMethod;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * FR-VAL-001: "Support FIFO, LIFO, weighted average, standard cost, and specific identification,
 * selectable per entity with per-item override." {@code id} is the legal entity id.
 *
 * <p>Modeling note: rather than adding a cost-method field onto the already-shipped
 * {@code LegalEntity}/{@code Item} aggregates (touching their entity/document/adapter mappings),
 * this policy lives standalone in the VAL module and is resolved by (entity, item) at cost time —
 * keeps this addition fully self-contained.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class CostMethodPolicy {
    private String legalEntityId;
    @Builder.Default
    private CostMethod defaultMethod = CostMethod.FIFO;
    @Builder.Default
    private Map<String, CostMethod> itemOverrides = new HashMap<>();
    @Builder.Default
    private int version = 0;

    public CostMethod resolve(String itemId) {
        return itemOverrides.getOrDefault(itemId, defaultMethod);
    }
}
