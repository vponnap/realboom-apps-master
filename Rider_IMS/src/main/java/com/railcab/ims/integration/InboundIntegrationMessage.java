package com.railcab.ims.integration;

import java.time.Instant;

import com.railcab.ims.enums.ImsEnums.IntegrationChannel;
import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.13 FR-INT-004/005: an inbound EDI transaction set or flat-file drop, journaled for
 * audit/replay. {@code transactionSetOrFileName} holds either an EDI transaction-set code (e.g.
 * "856") or a flat-file name, depending on {@code channel}.
 *
 * <p><b>Scope note:</b> this is intake/journaling only — it does NOT parse X12 EDI segment/loop
 * syntax or fixed-width/CSV file layouts into business objects (that needs a dedicated EDI
 * library and per-partner mapping specs, well beyond this phase). A real mapping gateway would
 * sit between this journal and, e.g., {@code receiving.ReceiptServiceUseCase} to turn an 856 ASN
 * into an actual expected receipt.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class InboundIntegrationMessage {
    private String id;
    private IntegrationChannel channel;
    private String transactionSetOrFileName;
    private String partnerId;
    private String rawPayload;

    @Builder.Default
    private IntegrationMessageStatus status = IntegrationMessageStatus.RECEIVED;

    private String errorReason;
    private Instant receivedAt;
    private Instant processedAt;
}
