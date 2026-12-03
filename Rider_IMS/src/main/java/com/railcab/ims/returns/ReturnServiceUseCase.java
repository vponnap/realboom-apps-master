package com.railcab.ims.returns;

import java.math.BigDecimal;

import com.railcab.ims.enums.ImsEnums.ReturnDisposition;
import com.railcab.ims.enums.ImsEnums.ReturnGrade;

public interface ReturnServiceUseCase {

    record RequestReturnInput(String originalMovementSetId, String legalEntityId, String siteId, String itemId,
                               BigDecimal quantity, String lot, String serial, String customerRef, String reasonCode,
                               String actorId) {}
    record ReturnOutput(ReturnOrder returnOrder) {}
    ReturnOutput requestReturn(RequestReturnInput input);

    /** FR-RTN-003: an unauthorised return, accepted to a holding location pending identification. */
    record ReceiveUnauthorisedReturnInput(String legalEntityId, String siteId, String itemId, BigDecimal quantity,
                                           String lot, String serial, String holdingLocationId, String actorId) {}
    ReturnOutput receiveUnauthorisedReturn(ReceiveUnauthorisedReturnInput input);

    record AuthoriseReturnInput(String returnId, boolean eligibilityOverride, String actorId) {}
    ReturnOutput authoriseReturn(AuthoriseReturnInput input);

    record ReceiveReturnInput(String returnId, BigDecimal receivedQuantity, String holdingLocationId, String actorId) {}
    ReturnOutput receiveReturn(ReceiveReturnInput input);

    record GradeReturnInput(String returnId, ReturnGrade grade, String actorId) {}
    ReturnOutput gradeReturn(GradeReturnInput input);

    record DispositionReturnInput(String returnId, ReturnDisposition disposition, String destLocationId,
                                   String dispositionReason, boolean shelfLifeOverride, String actorId) {}
    ReturnOutput dispositionReturn(DispositionReturnInput input);

    record CloseReturnInput(String returnId, String actorId) {}
    ReturnOutput closeReturn(CloseReturnInput input);

    record RejectReturnInput(String returnId, String reason, String actorId) {}
    ReturnOutput rejectReturn(RejectReturnInput input);

    record GetReturnInput(String returnId) {}
    ReturnOutput getReturn(GetReturnInput input);
}
