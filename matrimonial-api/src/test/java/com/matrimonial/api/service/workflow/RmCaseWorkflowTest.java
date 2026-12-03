package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.WorkflowProperties;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.RmAssignment;
import com.matrimonial.api.exception.InvalidRmAssignmentException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.RmAssignmentRepository;
import com.matrimonial.api.repository.RmNoteRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.ops.RmCaseService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Asking for an automatic relationship manager, and recording the one the workflow allocated. */
class RmCaseWorkflowTest {

    private final WorkflowClient client = mock(WorkflowClient.class);
    private final RmAssignmentRepository assignments = mock(RmAssignmentRepository.class);
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final WorkflowProperties properties = new WorkflowProperties();

    private RmCaseService service() {
        return new RmCaseService(assignments, mock(RmNoteRepository.class), profiles, mock(UserRepository.class),
                new RmCaseFlow(properties, client), com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    @Test
    void anAutomaticRequestOpensACaseTicketForTheMember() {
        properties.setEnabled(true);
        when(profiles.findById("p-1")).thenReturn(Optional.of(new Profile()));
        when(client.start(eq("matrimony-rm-case"), eq("RM_CASE"), eq("p-1"), any())).thenReturn("i-1");

        service().requestAutomaticAssignment("p-1");

        verify(client).start(eq("matrimony-rm-case"), eq("RM_CASE"), eq("p-1"), any());
    }

    @Test
    void whenTheFlowIsOffOrDownTheRequestIsRefusedClearlyAndNothingIsAssigned() {
        when(profiles.findById("p-1")).thenReturn(Optional.of(new Profile()));

        assertThatThrownBy(() -> service().requestAutomaticAssignment("p-1")).isInstanceOf(InvalidRmAssignmentException.class);
        verify(assignments, never()).save(any());
    }

    @Test
    void theAllocatedManagerBecomesTheMembersRmWithoutHavingSignedInHere() {
        when(profiles.findById("p-1")).thenReturn(Optional.of(new Profile()));
        when(assignments.findByProfileId("p-1")).thenReturn(Optional.empty());
        when(assignments.save(any())).thenAnswer(call -> call.getArgument(0));

        new RmCaseDecisionHandler(service()).apply(
                new WorkflowDecision("i-1", "RM_CASE", "p-1", "ALLOCATED", Map.of("allocatedTo", "rm-9")));

        ArgumentCaptor<RmAssignment> saved = ArgumentCaptor.forClass(RmAssignment.class);
        verify(assignments).save(saved.capture());
        assertThat(saved.getValue().getOpsUserId()).isEqualTo("rm-9");
        assertThat(saved.getValue().getProfileId()).isEqualTo("p-1");
    }

    @Test
    void closingMissingDataOrAnUnknownProfileChangesNothing() {
        RmCaseDecisionHandler handler = new RmCaseDecisionHandler(service());
        handler.apply(new WorkflowDecision("i-1", "RM_CASE", "p-1", "CLOSED", Map.of()));
        handler.apply(new WorkflowDecision("i-2", "RM_CASE", "p-1", "ALLOCATED", Map.of()));
        when(profiles.findById("gone")).thenReturn(Optional.empty());
        handler.apply(new WorkflowDecision("i-3", "RM_CASE", "gone", "ALLOCATED", Map.of("allocatedTo", "rm-9")));

        verify(assignments, never()).save(any());
    }

    @Test
    void aSecondAllocationReplacesTheManagerInPlace() {
        RmAssignment existing = RmAssignment.builder().profileId("p-1").opsUserId("rm-1").build();
        when(profiles.findById("p-1")).thenReturn(Optional.of(new Profile()));
        when(assignments.findByProfileId("p-1")).thenReturn(Optional.of(existing));
        when(assignments.save(any())).thenAnswer(call -> call.getArgument(0));

        service().recordWorkflowAssignment("p-1", "rm-2");

        assertThat(existing.getOpsUserId()).isEqualTo("rm-2");
    }
}
