package com.railcab.ims.traceability;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.security.ActorContext;

/** §5.4 Lot, batch & serial traceability (TRC). */
@RestController
public class TraceabilityController {

    private final TraceabilityServiceUseCase service;
    private final ActorContext actorContext;

    public TraceabilityController(TraceabilityServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record EnrichLotRequest(LocalDate manufactureDate, LocalDate expiryDate, String supplierLot, String coaDocumentRef) {}
    public record ReasonRequest(String reason) {}
    public record GenealogyRequest(List<String> parentLotNumbers) {}
    public record OpenRecallRequest(String reason, String itemId, List<String> lotNumbers) {}

    @GetMapping("/v1/items/{itemId}/lots/{lotNumber}")
    public Lot getLot(@PathVariable String itemId, @PathVariable String lotNumber) {
        return service.getLot(new TraceabilityServiceUseCase.GetLotInput(itemId, lotNumber)).lot();
    }

    @PostMapping("/v1/items/{itemId}/lots/{lotNumber}")
    public Lot enrichLot(@PathVariable String itemId, @PathVariable String lotNumber, @RequestBody EnrichLotRequest r) {
        return service.enrichLot(new TraceabilityServiceUseCase.EnrichLotInput(itemId, lotNumber, r.manufactureDate(),
                r.expiryDate(), r.supplierLot(), r.coaDocumentRef(), actorContext.currentActorId())).lot();
    }

    @PostMapping("/v1/items/{itemId}/lots/{lotNumber}/hold")
    public Lot holdLot(@PathVariable String itemId, @PathVariable String lotNumber, @RequestBody ReasonRequest r) {
        return service.holdLot(new TraceabilityServiceUseCase.HoldLotInput(itemId, lotNumber, r.reason(),
                actorContext.currentActorId())).lot();
    }

    @PostMapping("/v1/items/{itemId}/lots/{lotNumber}/release")
    public Lot releaseLot(@PathVariable String itemId, @PathVariable String lotNumber) {
        return service.releaseLot(new TraceabilityServiceUseCase.ReleaseLotInput(itemId, lotNumber,
                actorContext.currentActorId())).lot();
    }

    @PostMapping("/v1/items/{itemId}/lots/{lotNumber}/genealogy")
    public Lot recordGenealogy(@PathVariable String itemId, @PathVariable String lotNumber, @RequestBody GenealogyRequest r) {
        return service.recordGenealogy(new TraceabilityServiceUseCase.RecordGenealogyInput(itemId, lotNumber,
                r.parentLotNumbers(), actorContext.currentActorId())).lot();
    }

    @PostMapping("/v1/items/{itemId}/lots/mass-hold")
    public List<Lot> massHold(@PathVariable String itemId, @RequestParam String lotNumberPrefix, @RequestBody ReasonRequest r) {
        return service.massHold(new TraceabilityServiceUseCase.MassHoldInput(itemId, lotNumberPrefix, r.reason(),
                actorContext.currentActorId())).lots();
    }

    @GetMapping("/v1/items/{itemId}/lots/{lotNumber}/trace")
    public TraceabilityServiceUseCase.TraceOutput trace(@PathVariable String itemId, @PathVariable String lotNumber) {
        return service.trace(new TraceabilityServiceUseCase.TraceInput(itemId, lotNumber));
    }

    @GetMapping("/v1/items/{itemId}/lots/fefo-candidates")
    public List<Lot> fefoCandidates(@PathVariable String itemId) {
        return service.fefoCandidates(new TraceabilityServiceUseCase.FefoCandidatesInput(itemId)).lots();
    }

    @PostMapping("/v1/recalls")
    public Recall openRecall(@RequestBody OpenRecallRequest r) {
        return service.openRecall(new TraceabilityServiceUseCase.OpenRecallInput(r.reason(), r.itemId(), r.lotNumbers(),
                actorContext.currentActorId())).recall();
    }

    @PostMapping("/v1/recalls/{recallId}/close")
    public Recall closeRecall(@PathVariable String recallId) {
        return service.closeRecall(new TraceabilityServiceUseCase.CloseRecallInput(recallId,
                actorContext.currentActorId())).recall();
    }
}
