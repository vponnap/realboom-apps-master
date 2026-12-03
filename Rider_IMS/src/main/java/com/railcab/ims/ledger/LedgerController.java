package com.railcab.ims.ledger;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.common.PageResult;
import com.railcab.ims.security.ActorContext;

import jakarta.validation.Valid;

/** §9.2 the ledger's own core endpoints: POST /v1/movements, GET /v1/stock. */
@RestController
public class LedgerController {

    private final LedgerServiceUseCase service;
    private final ActorContext actorContext;

    public LedgerController(LedgerServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @PostMapping("/v1/movements")
    @ResponseStatus(HttpStatus.CREATED)
    public LedgerServiceUseCase.PostOutput post(@RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Device-Id", required = false) String deviceId,
            @Valid @RequestBody PostMovementsRequest request) {
        List<LedgerServiceUseCase.LineInput> lines = request.lines().stream()
                .map(l -> new LedgerServiceUseCase.LineInput(toEndpoint(l.source()), toEndpoint(l.dest()),
                        l.quantity(), l.unitCost(), l.currency()))
                .toList();
        return service.post(new LedgerServiceUseCase.PostInput(idempotencyKey, request.effectiveDate(),
                request.reasonCode(), request.documentRef(), lines, actorContext.currentActorId(), deviceId));
    }

    @PostMapping("/v1/movements/sets/{setId}/reverse")
    public LedgerServiceUseCase.ReverseOutput reverse(@PathVariable String setId,
            @Valid @RequestBody ReverseMovementSetRequest request) {
        return service.reverse(new LedgerServiceUseCase.ReverseInput(setId, request.reason(),
                actorContext.currentActorId()));
    }

    @GetMapping("/v1/stock")
    public PageResult<StockBucketBalance> stock(
            @RequestParam(required = false) String legalEntityId,
            @RequestParam(required = false) String siteId,
            @RequestParam(required = false) String locationId,
            @RequestParam(required = false) String itemId,
            @RequestParam(required = false) String lot,
            @RequestParam(required = false) String serial,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.enquire(new LedgerServiceUseCase.StockEnquiryInput(legalEntityId, siteId, locationId, itemId,
                lot, serial, page, size)).balances();
    }

    private LedgerServiceUseCase.EndpointInput toEndpoint(MovementEndpointRequest r) {
        return new LedgerServiceUseCase.EndpointInput(r.system(), r.legalEntityId(), r.siteId(), r.locationId(),
                r.itemId(), r.lot(), r.serial(), r.ownership(), r.status());
    }
}
