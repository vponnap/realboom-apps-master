package com.railcab.ims.valuation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.enums.ImsEnums.CostMethod;
import com.railcab.ims.security.ActorContext;

/** §5.10 Valuation & costing (VAL). */
@RestController
public class ValuationController {

    private final ValuationServiceUseCase service;
    private final ActorContext actorContext;

    public ValuationController(ValuationServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record OpenPeriodRequest(String legalEntityId, LocalDate periodStart, LocalDate periodEnd) {}
    public record ChangePeriodStatusRequest(ValuationServiceUseCase.CloseAction action) {}
    public record SetCostPolicyRequest(CostMethod defaultMethod, Map<String, CostMethod> itemOverrides) {}
    public record SetStandardCostRequest(BigDecimal cost, String currency, LocalDate effectiveFrom) {}

    @PostMapping("/v1/valuation/periods")
    public AccountingPeriod openPeriod(@RequestBody OpenPeriodRequest r) {
        return service.openPeriod(new ValuationServiceUseCase.OpenPeriodInput(r.legalEntityId(), r.periodStart(),
                r.periodEnd(), actorContext.currentActorId())).period();
    }

    @PostMapping("/v1/valuation/periods/{periodId}/status")
    public AccountingPeriod changePeriodStatus(@PathVariable String periodId, @RequestBody ChangePeriodStatusRequest r) {
        return service.changePeriodStatus(new ValuationServiceUseCase.ChangePeriodStatusInput(periodId, r.action(),
                actorContext.currentActorId())).period();
    }

    @PostMapping("/v1/valuation/legal-entities/{legalEntityId}/cost-policy")
    public CostMethodPolicy setCostPolicy(@PathVariable String legalEntityId, @RequestBody SetCostPolicyRequest r) {
        return service.setCostPolicy(new ValuationServiceUseCase.SetCostPolicyInput(legalEntityId, r.defaultMethod(),
                r.itemOverrides(), actorContext.currentActorId())).policy();
    }

    @PostMapping("/v1/valuation/items/{itemId}/legal-entities/{legalEntityId}/standard-cost")
    public StandardCost setStandardCost(@PathVariable String itemId, @PathVariable String legalEntityId,
            @RequestBody SetStandardCostRequest r) {
        return service.setStandardCost(new ValuationServiceUseCase.SetStandardCostInput(itemId, legalEntityId,
                r.cost(), r.currency(), r.effectiveFrom(), actorContext.currentActorId())).standardCost();
    }

    @GetMapping("/v1/valuation")
    public ValuationServiceUseCase.ValuationOutput getValuation(@RequestParam String itemId, @RequestParam String legalEntityId) {
        return service.getValuation(new ValuationServiceUseCase.ValuationInput(itemId, legalEntityId));
    }

    @GetMapping("/v1/valuation/ppv")
    public List<PurchasePriceVariance> getPpv(@RequestParam String itemId, @RequestParam String legalEntityId) {
        return service.getPurchasePriceVariance(new ValuationServiceUseCase.PpvInput(itemId, legalEntityId)).entries();
    }
}
