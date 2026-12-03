package com.railcab.ims.transfer;

import java.math.BigDecimal;

import com.railcab.ims.enums.ImsEnums.TransferPriceMethod;

public interface TransferServiceUseCase {

    record CreateTransferInput(String sourceSiteId, String sourceLocationId, String destSiteId, String itemId,
                                BigDecimal quantity, String lot, String serial, String actorId) {}
    record TransferOutput(TransferOrder transfer) {}
    TransferOutput createTransfer(CreateTransferInput input);

    record ReleaseTransferInput(String transferId, String actorId) {}
    TransferOutput releaseTransfer(ReleaseTransferInput input);

    record DespatchTransferInput(String transferId, TransferPriceMethod priceMethod, BigDecimal transferPrice,
                                  String currency, BigDecimal fxRate, String actorId) {}
    TransferOutput despatchTransfer(DespatchTransferInput input);

    record ReceiveTransferInput(String transferId, String destLocationId, BigDecimal actualReceivedQuantity,
                                 String actorId) {}
    TransferOutput receiveTransfer(ReceiveTransferInput input);

    record CloseTransferInput(String transferId, String actorId) {}
    TransferOutput closeTransfer(CloseTransferInput input);

    record CancelTransferInput(String transferId, String reason, String actorId) {}
    TransferOutput cancelTransfer(CancelTransferInput input);

    record GetTransferInput(String transferId) {}
    TransferOutput getTransfer(GetTransferInput input);
}
