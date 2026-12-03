package com.railcab.ims.valuation;

import java.util.List;

public interface PurchasePriceVarianceRepository {
    PurchasePriceVariance save(PurchasePriceVariance ppv);

    List<PurchasePriceVariance> findByItemIdAndLegalEntityId(String itemId, String legalEntityId);
}
