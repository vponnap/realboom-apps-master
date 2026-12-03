package com.railcab.ims.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.railcab.ims.common.PageResult;
import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;
import com.railcab.ims.enums.ImsEnums.SystemBucket;

public interface LedgerServiceUseCase {

    /** {@code systemBucket} non-null means this endpoint is a system bucket; all location fields are then ignored. */
    record EndpointInput(SystemBucket systemBucket, String legalEntityId, String siteId, String locationId,
                          String itemId, String lot, String serial, OwnershipType ownership, BucketStatus status) {}

    record LineInput(EndpointInput source, EndpointInput dest, BigDecimal quantity, BigDecimal unitCost,
                      String currency) {}

    record PostInput(String idempotencyKey, LocalDate effectiveDate, String reasonCode, String documentRef,
                      List<LineInput> lines, String actorId, String deviceId) {}
    record PostOutput(MovementSet movementSet, List<Movement> movements) {}
    PostOutput post(PostInput input);

    record ReverseInput(String movementSetId, String reason, String actorId) {}
    record ReverseOutput(MovementSet movementSet, List<Movement> movements) {}
    ReverseOutput reverse(ReverseInput input);

    record StockEnquiryInput(String legalEntityId, String siteId, String locationId, String itemId, String lot,
                              String serial, int page, int size) {}
    record StockEnquiryOutput(PageResult<StockBucketBalance> balances) {}
    StockEnquiryOutput enquire(StockEnquiryInput input);
}
