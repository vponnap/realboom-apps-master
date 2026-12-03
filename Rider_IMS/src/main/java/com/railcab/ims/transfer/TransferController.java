package com.railcab.ims.transfer;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.enums.ImsEnums.TransferPriceMethod;
import com.railcab.ims.security.ActorContext;

/** §5.6 Inter-site transfers (TRF). */
@RestController
public class TransferController {

    private final TransferServiceUseCase service;
    private final ActorContext actorContext;

    public TransferController(TransferServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record CreateTransferRequest(String sourceSiteId, String sourceLocationId, String destSiteId,
            String itemId, BigDecimal quantity, String lot, String serial) {}
    public record DespatchTransferRequest(TransferPriceMethod priceMethod, BigDecimal transferPrice, String currency,
            BigDecimal fxRate) {}
    public record ReceiveTransferRequest(String destLocationId, BigDecimal actualReceivedQuantity) {}
    public record ReasonRequest(String reason) {}

    @PostMapping("/v1/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    public TransferOrder create(@RequestBody CreateTransferRequest r) {
        return service.createTransfer(new TransferServiceUseCase.CreateTransferInput(r.sourceSiteId(),
                r.sourceLocationId(), r.destSiteId(), r.itemId(), r.quantity(), r.lot(), r.serial(),
                actorContext.currentActorId())).transfer();
    }

    @GetMapping("/v1/transfers/{id}")
    public TransferOrder get(@PathVariable String id) {
        return service.getTransfer(new TransferServiceUseCase.GetTransferInput(id)).transfer();
    }

    @PostMapping("/v1/transfers/{id}/release")
    public TransferOrder release(@PathVariable String id) {
        return service.releaseTransfer(new TransferServiceUseCase.ReleaseTransferInput(id, actorContext.currentActorId())).transfer();
    }

    @PostMapping("/v1/transfers/{id}/despatch")
    public TransferOrder despatch(@PathVariable String id, @RequestBody DespatchTransferRequest r) {
        return service.despatchTransfer(new TransferServiceUseCase.DespatchTransferInput(id, r.priceMethod(),
                r.transferPrice(), r.currency(), r.fxRate(), actorContext.currentActorId())).transfer();
    }

    @PostMapping("/v1/transfers/{id}/receive")
    public TransferOrder receive(@PathVariable String id, @RequestBody ReceiveTransferRequest r) {
        return service.receiveTransfer(new TransferServiceUseCase.ReceiveTransferInput(id, r.destLocationId(),
                r.actualReceivedQuantity(), actorContext.currentActorId())).transfer();
    }

    @PostMapping("/v1/transfers/{id}/close")
    public TransferOrder close(@PathVariable String id) {
        return service.closeTransfer(new TransferServiceUseCase.CloseTransferInput(id, actorContext.currentActorId())).transfer();
    }

    @PostMapping("/v1/transfers/{id}/cancel")
    public TransferOrder cancel(@PathVariable String id, @RequestBody ReasonRequest r) {
        return service.cancelTransfer(new TransferServiceUseCase.CancelTransferInput(id, r.reason(),
                actorContext.currentActorId())).transfer();
    }
}
