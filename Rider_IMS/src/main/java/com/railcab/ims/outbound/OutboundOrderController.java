package com.railcab.ims.outbound;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.enums.ImsEnums.DemandChannel;
import com.railcab.ims.security.ActorContext;

/** §5.5 Picking, packing & shipping (OUT). */
@RestController
public class OutboundOrderController {

    private final OutboundOrderServiceUseCase service;
    private final ActorContext actorContext;

    public OutboundOrderController(OutboundOrderServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record CreateOrderRequest(DemandChannel channel, String sourceRef, String legalEntityId, String siteId,
            String customerRef, int priority, LocalDate promisedDate,
            List<OutboundOrderServiceUseCase.RequestedLine> lines) {}
    public record ReleaseRequest(String waveId) {}
    public record RecordPickRequest(int lineIndex, BigDecimal pickedQuantity, String scannedLocationId,
            String scannedItemId, String scannedLot, String scannedSerial) {}
    public record PackLineRequest(int lineIndex, BigDecimal packedQuantity) {}
    public record ManifestRequest(String carrierRef) {}
    public record ReasonRequest(String reason) {}

    @PostMapping("/v1/outbound-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OutboundOrder create(@RequestBody CreateOrderRequest r) {
        return service.createOrder(new OutboundOrderServiceUseCase.CreateOrderInput(r.channel(), r.sourceRef(),
                r.legalEntityId(), r.siteId(), r.customerRef(), r.priority(), r.promisedDate(), r.lines(),
                actorContext.currentActorId())).order();
    }

    @GetMapping("/v1/outbound-orders/{id}")
    public OutboundOrder get(@PathVariable String id) {
        return service.get(new OutboundOrderServiceUseCase.GetInput(id)).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/allocate")
    public OutboundOrder allocate(@PathVariable String id) {
        return service.allocate(new OutboundOrderServiceUseCase.AllocateInput(id, actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/release")
    public OutboundOrder release(@PathVariable String id, @RequestBody ReleaseRequest r) {
        return service.release(new OutboundOrderServiceUseCase.ReleaseInput(id, r.waveId(), actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/start-picking")
    public OutboundOrder startPicking(@PathVariable String id) {
        return service.startPicking(new OutboundOrderServiceUseCase.StartPickingInput(id, actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/pick")
    public OutboundOrder recordPick(@PathVariable String id, @RequestBody RecordPickRequest r) {
        return service.recordPick(new OutboundOrderServiceUseCase.RecordPickInput(id, r.lineIndex(), r.pickedQuantity(),
                r.scannedLocationId(), r.scannedItemId(), r.scannedLot(), r.scannedSerial(),
                actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/complete-picking")
    public OutboundOrder completePicking(@PathVariable String id) {
        return service.completePicking(new OutboundOrderServiceUseCase.CompletePickingInput(id,
                actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/pack")
    public OutboundOrder packLine(@PathVariable String id, @RequestBody PackLineRequest r) {
        return service.packLine(new OutboundOrderServiceUseCase.PackLineInput(id, r.lineIndex(), r.packedQuantity(),
                actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/complete-packing")
    public OutboundOrder completePacking(@PathVariable String id) {
        return service.completePacking(new OutboundOrderServiceUseCase.CompletePackingInput(id,
                actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/manifest")
    public OutboundOrder manifest(@PathVariable String id, @RequestBody ManifestRequest r) {
        return service.manifest(new OutboundOrderServiceUseCase.ManifestInput(id, r.carrierRef(),
                actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/despatch")
    public OutboundOrder despatch(@PathVariable String id) {
        return service.despatch(new OutboundOrderServiceUseCase.DespatchInput(id, actorContext.currentActorId())).order();
    }

    @PostMapping("/v1/outbound-orders/{id}/cancel")
    public OutboundOrder cancel(@PathVariable String id, @RequestBody ReasonRequest r) {
        return service.cancel(new OutboundOrderServiceUseCase.CancelInput(id, r.reason(),
                actorContext.currentActorId())).order();
    }
}
