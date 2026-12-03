package com.railcab.ims.traceability;

import java.time.LocalDate;
import java.util.List;

import com.railcab.ims.ledger.Movement;

public interface TraceabilityServiceUseCase {

    record GetLotInput(String itemId, String lotNumber) {}
    record LotOutput(Lot lot) {}
    LotOutput getLot(GetLotInput input);

    record EnrichLotInput(String itemId, String lotNumber, LocalDate manufactureDate, LocalDate expiryDate,
                           String supplierLot, String coaDocumentRef, String actorId) {}
    LotOutput enrichLot(EnrichLotInput input);

    record HoldLotInput(String itemId, String lotNumber, String reason, String actorId) {}
    LotOutput holdLot(HoldLotInput input);

    record ReleaseLotInput(String itemId, String lotNumber, String actorId) {}
    LotOutput releaseLot(ReleaseLotInput input);

    /** FR-TRC-005: hold every lot of an item whose lot number starts with the given prefix (range/supplier-lot style hold). */
    record MassHoldInput(String itemId, String lotNumberPrefix, String reason, String actorId) {}
    record MassHoldOutput(List<Lot> lots) {}
    MassHoldOutput massHold(MassHoldInput input);

    /** FR-TRC-002: record a genealogy link — child lot created from one or more parent lots (repack/rework/blend). */
    record RecordGenealogyInput(String itemId, String childLotNumber, List<String> parentLotNumbers, String actorId) {}
    LotOutput recordGenealogy(RecordGenealogyInput input);

    record OpenRecallInput(String reason, String itemId, List<String> lotNumbers, String actorId) {}
    record RecallOutput(Recall recall) {}
    RecallOutput openRecall(OpenRecallInput input);

    record CloseRecallInput(String recallId, String actorId) {}
    RecallOutput closeRecall(CloseRecallInput input);

    /** FR-TRC-003/004: combined forward+backward trace for one item/lot — genealogy plus every movement referencing it. */
    record TraceInput(String itemId, String lotNumber) {}
    record TraceOutput(Lot lot, List<Lot> parentLots, List<Movement> movements) {}
    TraceOutput trace(TraceInput input);

    /** FR-TRC-007: earliest-expiring allocatable lots for an item, FEFO order. */
    record FefoCandidatesInput(String itemId) {}
    record FefoCandidatesOutput(List<Lot> lots) {}
    FefoCandidatesOutput fefoCandidates(FefoCandidatesInput input);
}
