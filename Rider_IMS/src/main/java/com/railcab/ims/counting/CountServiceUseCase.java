package com.railcab.ims.counting;

import java.math.BigDecimal;

public interface CountServiceUseCase {

    record PlanCountInput(String legalEntityId, String siteId, String locationId, String itemId, String actorId) {}
    record CountOutput(CountDocument count) {}
    CountOutput planCount(PlanCountInput input);

    record AssignCountInput(String countId, String assignedTo, String actorId) {}
    CountOutput assignCount(AssignCountInput input);

    record StartCountingInput(String countId, String actorId) {}
    CountOutput startCounting(StartCountingInput input);

    /** FR-CNT-003 blind: the caller never sees expected quantity, only submits what they counted. */
    record SubmitCountInput(String countId, BigDecimal countedQuantity, String actorId) {}
    CountOutput submitCount(SubmitCountInput input);

    /** FR-CNT-004: must be performed by an operator different from the original count. */
    record SubmitRecountInput(String countId, BigDecimal countedQuantity, String actorId) {}
    CountOutput submitRecount(SubmitRecountInput input);

    record ApproveVarianceInput(String countId, String rootCauseCode, String actorId) {}
    CountOutput approveVariance(ApproveVarianceInput input);

    record RejectVarianceInput(String countId, String reason, String actorId) {}
    CountOutput rejectVariance(RejectVarianceInput input);

    record GetCountInput(String countId) {}
    CountOutput getCount(GetCountInput input);
}
