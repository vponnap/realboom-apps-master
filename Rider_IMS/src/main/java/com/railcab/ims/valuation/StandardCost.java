package com.railcab.ims.valuation;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §4.2/§7.5 BR-052: the standard cost an item is carried at under the STANDARD method. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class StandardCost {
    private String id;
    private String itemId;
    private String legalEntityId;
    private BigDecimal cost;
    private String currency;
    private LocalDate effectiveFrom;
    @Builder.Default
    private int version = 0;

    public static String idOf(String itemId, String legalEntityId) {
        return itemId + ":" + legalEntityId;
    }
}
