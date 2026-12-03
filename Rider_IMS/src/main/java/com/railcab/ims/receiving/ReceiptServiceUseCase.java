package com.railcab.ims.receiving;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.railcab.ims.enums.ImsEnums.ReceiptSourceType;

public interface ReceiptServiceUseCase {

    record OpenReceiptInput(ReceiptSourceType sourceType, String sourceRef, String legalEntityId, String siteId,
                             String supplierRef, String blindReason, String blindApprover, String actorId) {}
    record ReceiptOutput(ReceiptDocument receipt) {}
    ReceiptOutput openReceipt(OpenReceiptInput input);

    record AddLineInput(String receiptId, String itemId, BigDecimal expectedQuantity, BigDecimal receivedQuantity,
                         String lot, String serial, LocalDate expiryDate, BigDecimal unitCost,
                         boolean requiresInspection, boolean damaged, String notes, boolean overToleranceApproved,
                         String overToleranceApprover, boolean shelfLifeOverride, String actorId) {}
    ReceiptOutput addLine(AddLineInput input);

    record PostReceiptInput(String receiptId, LocalDate effectiveDate, String actorId) {}
    ReceiptOutput postReceipt(PostReceiptInput input);

    record ReleaseFromQuarantineInput(String receiptId, int lineIndex, String actorId) {}
    ReceiptOutput releaseFromQuarantine(ReleaseFromQuarantineInput input);

    record CloseReceiptInput(String receiptId, String actorId) {}
    record CloseReceiptOutput(ReceiptDocument receipt, List<LineVariance> variances) {}
    record LineVariance(String itemId, BigDecimal expectedQuantity, BigDecimal receivedQuantity, BigDecimal variance) {}
    CloseReceiptOutput closeReceipt(CloseReceiptInput input);

    record ReverseReceiptInput(String receiptId, String reason, String actorId) {}
    ReceiptOutput reverseReceipt(ReverseReceiptInput input);

    record GetReceiptInput(String receiptId) {}
    ReceiptOutput getReceipt(GetReceiptInput input);
}
