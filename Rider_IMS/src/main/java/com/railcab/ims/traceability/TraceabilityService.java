package com.railcab.ims.traceability;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.LotQualityStatus;
import com.railcab.ims.enums.ImsEnums.RecallStatus;
import com.railcab.ims.ledger.Movement;
import com.railcab.ims.ledger.MovementRepository;

@Service
public class TraceabilityService implements TraceabilityServiceUseCase {

    private final LotRepository lotRepository;
    private final RecallRepository recallRepository;
    private final MovementRepository movementRepository;
    private final AuditRecorder auditRecorder;

    public TraceabilityService(LotRepository lotRepository, RecallRepository recallRepository,
            MovementRepository movementRepository, AuditRecorder auditRecorder) {
        this.lotRepository = lotRepository;
        this.recallRepository = recallRepository;
        this.movementRepository = movementRepository;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public LotOutput getLot(GetLotInput input) {
        return new LotOutput(findLot(input.itemId(), input.lotNumber()));
    }

    @Override
    public LotOutput enrichLot(EnrichLotInput input) {
        Lot lot = findOrCreateLot(input.itemId(), input.lotNumber(), input.actorId());
        Lot updated = lot.toBuilder()
                .manufactureDate(input.manufactureDate())
                .expiryDate(input.expiryDate())
                .supplierLot(input.supplierLot())
                .coaDocumentRef(input.coaDocumentRef())
                .version(lot.getVersion() + 1)
                .audit(lot.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new LotOutput(lotRepository.save(updated));
    }

    @Override
    public LotOutput holdLot(HoldLotInput input) {
        Lot lot = findOrCreateLot(input.itemId(), input.lotNumber(), input.actorId());
        Lot updated = transitionQuality(lot, LotQualityStatus.HOLD, input.reason(), input.actorId());
        return new LotOutput(updated);
    }

    @Override
    public LotOutput releaseLot(ReleaseLotInput input) {
        Lot lot = findLot(input.itemId(), input.lotNumber());
        if (lot.getRecallId() != null) {
            throw new BusinessRuleViolationException("BR-043", "Lot is under an open recall; close the recall to release it");
        }
        Lot updated = transitionQuality(lot, LotQualityStatus.RELEASED, null, input.actorId());
        return new LotOutput(updated);
    }

    @Override
    public MassHoldOutput massHold(MassHoldInput input) {
        List<Lot> matches = lotRepository.findByItemIdAndLotNumberStartingWith(input.itemId(), input.lotNumberPrefix());
        List<Lot> held = new ArrayList<>();
        for (Lot lot : matches) {
            held.add(transitionQuality(lot, LotQualityStatus.HOLD, input.reason(), input.actorId()));
        }
        auditRecorder.record("Lot", input.itemId() + ":" + input.lotNumberPrefix() + "*", "MASS_HOLD",
                input.actorId(), null, held.size() + " lot(s) held", input.reason());
        return new MassHoldOutput(held);
    }

    @Override
    public LotOutput recordGenealogy(RecordGenealogyInput input) {
        Lot child = findOrCreateLot(input.itemId(), input.childLotNumber(), input.actorId());
        java.util.Set<String> parentIds = new java.util.HashSet<>(child.getParentLotIds());
        for (String parentLotNumber : input.parentLotNumbers()) {
            // Parents must already exist — genealogy links known stock, it doesn't fabricate history.
            findLot(input.itemId(), parentLotNumber);
            parentIds.add(Lot.idOf(input.itemId(), parentLotNumber));
        }
        Lot updated = child.toBuilder()
                .parentLotIds(parentIds)
                .version(child.getVersion() + 1)
                .audit(child.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new LotOutput(lotRepository.save(updated));
    }

    @Override
    @Transactional
    public RecallOutput openRecall(OpenRecallInput input) {
        String recallId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        java.util.Set<String> lotIds = new java.util.HashSet<>();
        for (String lotNumber : input.lotNumbers()) {
            Lot lot = findOrCreateLot(input.itemId(), lotNumber, input.actorId());
            Lot updated = lot.toBuilder()
                    .recallId(recallId)
                    .version(lot.getVersion() + 1)
                    .audit(lot.getAudit().touchedBy(input.actorId(), now))
                    .build();
            lotRepository.save(updated);
            lotIds.add(updated.getId());
        }
        Recall recall = recallRepository.save(Recall.builder()
                .id(recallId).reason(input.reason()).lotIds(lotIds)
                .status(RecallStatus.OPEN).openedBy(input.actorId()).openedAt(now)
                .build());
        auditRecorder.record("Recall", recallId, "OPEN", input.actorId(), null,
                lotIds.size() + " lot(s) in scope", input.reason());
        return new RecallOutput(recall);
    }

    @Override
    @Transactional
    public RecallOutput closeRecall(CloseRecallInput input) {
        Recall recall = recallRepository.findById(input.recallId())
                .orElseThrow(() -> new NotFoundException("Recall " + input.recallId() + " not found"));
        if (recall.getStatus() == RecallStatus.CLOSED) {
            throw new BusinessRuleViolationException("RECALL-STATE", "Recall " + input.recallId() + " is already closed");
        }
        Instant now = Instant.now();
        for (String lotId : recall.getLotIds()) {
            lotRepository.findById(lotId).ifPresent(lot -> lotRepository.save(lot.toBuilder()
                    .recallId(null)
                    .version(lot.getVersion() + 1)
                    .audit(lot.getAudit().touchedBy(input.actorId(), now))
                    .build()));
        }
        Recall closed = recallRepository.save(recall.toBuilder()
                .status(RecallStatus.CLOSED).closedBy(input.actorId()).closedAt(now)
                .build());
        auditRecorder.record("Recall", closed.getId(), "CLOSE", input.actorId(), "OPEN", "CLOSED", null);
        return new RecallOutput(closed);
    }

    @Override
    public TraceOutput trace(TraceInput input) {
        Lot lot = findLot(input.itemId(), input.lotNumber());
        List<Lot> parents = new ArrayList<>();
        for (String parentId : lot.getParentLotIds()) {
            lotRepository.findById(parentId).ifPresent(parents::add);
        }
        List<Movement> movements = movementRepository.findByItemIdAndLotOrderByPostedAtAsc(input.itemId(), input.lotNumber());
        return new TraceOutput(lot, parents, movements);
    }

    @Override
    public FefoCandidatesOutput fefoCandidates(FefoCandidatesInput input) {
        return new FefoCandidatesOutput(
                lotRepository.findAllocatableByItemOrderByExpiryAsc(input.itemId(), LocalDate.now()));
    }

    private Lot transitionQuality(Lot lot, LotQualityStatus to, String reason, String actorId) {
        Lot updated = lot.toBuilder()
                .qualityStatus(to)
                .version(lot.getVersion() + 1)
                .audit(lot.getAudit().touchedBy(actorId, Instant.now()))
                .build();
        Lot saved = lotRepository.save(updated);
        auditRecorder.record("Lot", saved.getId(), to.name(), actorId, lot.getQualityStatus().name(), to.name(), reason);
        return saved;
    }

    private Lot findLot(String itemId, String lotNumber) {
        return lotRepository.findById(Lot.idOf(itemId, lotNumber))
                .orElseThrow(() -> new NotFoundException("Lot " + lotNumber + " not found for item " + itemId));
    }

    private Lot findOrCreateLot(String itemId, String lotNumber, String actorId) {
        String id = Lot.idOf(itemId, lotNumber);
        return lotRepository.findById(id).orElseGet(() -> lotRepository.save(Lot.builder()
                .id(id).itemId(itemId).lotNumber(lotNumber)
                .audit(AuditInfo.createdBy(actorId, Instant.now()))
                .build()));
    }
}
