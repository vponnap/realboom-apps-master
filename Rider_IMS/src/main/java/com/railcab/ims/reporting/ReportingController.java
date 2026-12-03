package com.railcab.ims.reporting;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.common.PageResult;
import com.railcab.ims.integration.IntegrationServiceUseCase;
import com.railcab.ims.ledger.LedgerServiceUseCase;
import com.railcab.ims.ledger.StockBucketBalance;
import com.railcab.ims.valuation.ValuationServiceUseCase;

/**
 * §10 Reports catalog (RPT). A thin read-composition layer over other modules' own use cases —
 * deliberately NOT a generic reporting engine (no scheduling, no CSV/XLSX/PDF export, FR-RPT-001/
 * 002), since building one honestly needs its own data-warehouse-style read model, which is out of
 * reach for this phase.
 *
 * <p>Only the handful of reports below are exposed, because they're the ones cleanly reachable
 * through another module's already-published use-case interface without adding new cross-module
 * query methods to modules whose ports were designed for their own workflows, not for reporting
 * (e.g. {@code CountRepository}/{@code RoleAssignmentRepository} only support the exact lookups
 * their own services need — "list every count" or "list every assignment" isn't one of them).
 * §10's other ~25 reports (RPT-002 through RPT-065, excluding the three below) are NOT built.
 */
@RestController
public class ReportingController {

    private final LedgerServiceUseCase ledgerService;
    private final ValuationServiceUseCase valuationService;
    private final IntegrationServiceUseCase integrationService;

    public ReportingController(LedgerServiceUseCase ledgerService, ValuationServiceUseCase valuationService,
            IntegrationServiceUseCase integrationService) {
        this.ledgerService = ledgerService;
        this.valuationService = valuationService;
        this.integrationService = integrationService;
    }

    /** RPT-001 Stock on hand. */
    @GetMapping("/v1/reports/stock-on-hand")
    public PageResult<StockBucketBalance> stockOnHand(
            @RequestParam(required = false) String legalEntityId, @RequestParam(required = false) String siteId,
            @RequestParam(required = false) String locationId, @RequestParam(required = false) String itemId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return ledgerService.enquire(new LedgerServiceUseCase.StockEnquiryInput(legalEntityId, siteId, locationId,
                itemId, null, null, page, size)).balances();
    }

    /** RPT-040 Stock valuation. */
    @GetMapping("/v1/reports/valuation")
    public ValuationServiceUseCase.ValuationOutput valuation(@RequestParam String itemId, @RequestParam String legalEntityId) {
        return valuationService.getValuation(new ValuationServiceUseCase.ValuationInput(itemId, legalEntityId));
    }

    /** RPT-067 Integration health. */
    @GetMapping("/v1/reports/integration-health")
    public IntegrationServiceUseCase.HealthOutput integrationHealth() {
        return integrationService.getHealth(new IntegrationServiceUseCase.HealthInput());
    }
}
