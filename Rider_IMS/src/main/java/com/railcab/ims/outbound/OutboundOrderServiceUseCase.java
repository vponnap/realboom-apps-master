package com.railcab.ims.outbound;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.railcab.ims.enums.ImsEnums.DemandChannel;

public interface OutboundOrderServiceUseCase {

    record RequestedLine(String itemId, BigDecimal quantity) {}
    record CreateOrderInput(DemandChannel channel, String sourceRef, String legalEntityId, String siteId,
                             String customerRef, int priority, LocalDate promisedDate, List<RequestedLine> lines,
                             String actorId) {}
    record OrderOutput(OutboundOrder order) {}
    OrderOutput createOrder(CreateOrderInput input);

    record AllocateInput(String orderId, String actorId) {}
    OrderOutput allocate(AllocateInput input);

    record ReleaseInput(String orderId, String waveId, String actorId) {}
    OrderOutput release(ReleaseInput input);

    record StartPickingInput(String orderId, String actorId) {}
    OrderOutput startPicking(StartPickingInput input);

    record RecordPickInput(String orderId, int lineIndex, BigDecimal pickedQuantity, String scannedLocationId,
                            String scannedItemId, String scannedLot, String scannedSerial, String actorId) {}
    OrderOutput recordPick(RecordPickInput input);

    record CompletePickingInput(String orderId, String actorId) {}
    OrderOutput completePicking(CompletePickingInput input);

    record PackLineInput(String orderId, int lineIndex, BigDecimal packedQuantity, String actorId) {}
    OrderOutput packLine(PackLineInput input);

    record CompletePackingInput(String orderId, String actorId) {}
    OrderOutput completePacking(CompletePackingInput input);

    record ManifestInput(String orderId, String carrierRef, String actorId) {}
    OrderOutput manifest(ManifestInput input);

    record DespatchInput(String orderId, String actorId) {}
    OrderOutput despatch(DespatchInput input);

    record CancelInput(String orderId, String reason, String actorId) {}
    OrderOutput cancel(CancelInput input);

    record GetInput(String orderId) {}
    OrderOutput get(GetInput input);
}
