package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.WorkflowProperties;
import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.service.ops.PhotoVerificationService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Starting the photo-verification flow and applying its decision. */
class PhotoVerificationWorkflowTest {

    private final WorkflowClient client = mock(WorkflowClient.class);
    private final PhotoVerificationService photos = mock(PhotoVerificationService.class);
    private final PhotoVerificationDecisionHandler handler = new PhotoVerificationDecisionHandler(photos);

    private static WorkflowDecision decision(String outcome, Map<String, Object> variables) {
        return new WorkflowDecision("i-1", WorkflowConstants.SUBJECT_PHOTO_VERIFICATION, "ph-1", outcome, variables);
    }

    @Test
    void anUploadOpensATicketOnlyWhenTheFlowIsOn() {
        WorkflowProperties off = new WorkflowProperties();
        assertThat(new PhotoVerificationFlow(off, client).submit("ph-1")).isFalse();
        verifyNoInteractions(client);

        WorkflowProperties on = new WorkflowProperties();
        on.setEnabled(true);
        when(client.start(eq("matrimony-photo-verification"), eq("PHOTO_VERIFICATION"), eq("ph-1"), any())).thenReturn("i-1");
        assertThat(new PhotoVerificationFlow(on, client).submit("ph-1")).isTrue();
    }

    @Test
    void anApprovalMarksTheWaitingPhotoVerifiedByTheModerator() {
        when(photos.isAwaitingVerification("ph-1")).thenReturn(true);

        handler.apply(decision("APPROVED", Map.of("decidedBy", "mod-3")));

        verify(photos).verify("mod-3", "ph-1");
    }

    @Test
    void aRejectionTakesThePhotoDownWithTheReasonOrADefault() {
        when(photos.isAwaitingVerification("ph-1")).thenReturn(true);

        handler.apply(decision("REJECTED", Map.of("reason", "face not visible")));
        handler.apply(decision("REJECTED", null));

        verify(photos).reject("ph-1", "face not visible");
        verify(photos).reject("ph-1", WorkflowConstants.DEFAULT_REJECTION_REASON);
    }

    @Test
    void aPhotoNoLongerWaitingIsLeftAloneAndARacingRemovalIsTolerated() {
        when(photos.isAwaitingVerification("ph-1")).thenReturn(false);
        handler.apply(decision("APPROVED", Map.of()));
        verify(photos, never()).verify(anyString(), anyString());

        when(photos.isAwaitingVerification("ph-1")).thenReturn(true);
        doThrow(new PhotoNotFoundException()).when(photos).reject(anyString(), anyString());
        handler.apply(decision("REJECTED", Map.of()));
    }
}
