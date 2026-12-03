package com.railcab.ims.valuation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.railcab.ims.enums.ImsEnums.CostMethod;

public interface ValuationServiceUseCase {

    record OpenPeriodInput(String legalEntityId, LocalDate periodStart, LocalDate periodEnd, String actorId) {}
    record PeriodOutput(AccountingPeriod period) {}
    PeriodOutput openPeriod(OpenPeriodInput input);

    enum CloseAction { SOFT_CLOSE, HARD_CLOSE, REOPEN }
    record ChangePeriodStatusInput(String periodId, CloseAction action, String actorId) {}
    PeriodOutput changePeriodStatus(ChangePeriodStatusInput input);

    record SetCostPolicyInput(String legalEntityId, CostMethod defaultMethod, Map<String, CostMethod> itemOverrides,
                               String actorId) {}
    record CostPolicyOutput(CostMethodPolicy policy) {}
    CostPolicyOutput setCostPolicy(SetCostPolicyInput input);

    record SetStandardCostInput(String itemId, String legalEntityId, BigDecimal cost, String currency,
                                 LocalDate effectiveFrom, String actorId) {}
    record StandardCostOutput(StandardCost standardCost) {}
    StandardCostOutput setStandardCost(SetStandardCostInput input);

    /** FR-VAL-010 (current-state only — see ValuationService's class comment on the historical-date limitation). */
    record ValuationInput(String itemId, String legalEntityId) {}
    record ValuationOutput(BigDecimal totalValue, String currency) {}
    ValuationOutput getValuation(ValuationInput input);

    record PpvInput(String itemId, String legalEntityId) {}
    record PpvOutput(List<PurchasePriceVariance> entries) {}
    PpvOutput getPurchasePriceVariance(PpvInput input);
}
