package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.RmAssignment;
import com.matrimonial.api.domain.RmNote;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AddRmNoteRequest;
import com.matrimonial.api.dto.AssignRmRequest;
import com.matrimonial.api.dto.RmAssignmentResponse;
import com.matrimonial.api.dto.RmNoteResponse;
import com.matrimonial.api.exception.InvalidRmAssignmentException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.exception.RmAssignmentNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.RmAssignmentRepository;
import com.matrimonial.api.repository.RmNoteRepository;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RmCaseServiceTest {

    @Mock
    private RmAssignmentRepository rmAssignmentRepository;

    @Mock
    private RmNoteRepository rmNoteRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    @org.junit.jupiter.api.BeforeEach
    void allowAllOrganizations() {
        org.mockito.Mockito.lenient().when(organizationVisibility.callerCanSee(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.lenient().when(organizationVisibility.callerCanSeeUser(org.mockito.ArgumentMatchers.any())).thenReturn(true);
    }

    @InjectMocks
    private RmCaseService rmCaseService;

    private Profile profile() {
        return Profile.builder().id("profile-1").fullName("Priya").build();
    }

    private User opsUser(String id) {
        return User.builder().id(id).email("ops1@example.com").roles(List.of(DomainEnums.Role.OPS)).build();
    }

    @Test
    void assignDefaultsToCallingOpsUserWhenNotSpecified() {
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile()));
        when(userRepository.findById("ops-1")).thenReturn(Optional.of(opsUser("ops-1")));
        when(rmAssignmentRepository.findByProfileId("profile-1")).thenReturn(Optional.empty());
        when(rmAssignmentRepository.save(any(RmAssignment.class))).thenAnswer(inv -> inv.getArgument(0));

        RmAssignmentResponse response = rmCaseService.assign("ops-1", "profile-1", new AssignRmRequest());

        assertThat(response.getOpsUserId()).isEqualTo("ops-1");
        assertThat(response.getOpsUserEmail()).isEqualTo("ops1@example.com");
        assertThat(response.getProfileFullName()).isEqualTo("Priya");
    }

    @Test
    void assignRejectsNonOpsUser() {
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile()));
        User customer = User.builder().id("user-x").roles(List.of(DomainEnums.Role.CUSTOMER)).build();
        when(userRepository.findById("user-x")).thenReturn(Optional.of(customer));

        AssignRmRequest request = new AssignRmRequest();
        request.setOpsUserId("user-x");

        assertThatThrownBy(() -> rmCaseService.assign("ops-1", "profile-1", request))
                .isInstanceOf(InvalidRmAssignmentException.class);
    }

    @Test
    void assignThrowsWhenProfileMissing() {
        when(profileRepository.findById("profile-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> rmCaseService.assign("ops-1", "profile-1", new AssignRmRequest()))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void reassignUpdatesExistingRow() {
        RmAssignment existing = RmAssignment.builder().id("ra-1").profileId("profile-1").opsUserId("ops-1").build();
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile()));
        when(userRepository.findById("ops-2")).thenReturn(Optional.of(opsUser("ops-2")));
        when(rmAssignmentRepository.findByProfileId("profile-1")).thenReturn(Optional.of(existing));
        when(rmAssignmentRepository.save(any(RmAssignment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignRmRequest request = new AssignRmRequest();
        request.setOpsUserId("ops-2");

        RmAssignmentResponse response = rmCaseService.assign("ops-1", "profile-1", request);

        assertThat(response.getOpsUserId()).isEqualTo("ops-2");
    }

    @Test
    void getAssignmentThrowsWhenNoneExists() {
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile()));
        when(rmAssignmentRepository.findByProfileId("profile-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> rmCaseService.getAssignment("profile-1"))
                .isInstanceOf(RmAssignmentNotFoundException.class);
    }

    @Test
    void addNoteSavesAndReturnsResponse() {
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile()));
        when(rmNoteRepository.save(any(RmNote.class))).thenAnswer(inv -> {
            RmNote note = inv.getArgument(0);
            note.setId("note-1");
            return note;
        });
        when(userRepository.findById("ops-1")).thenReturn(Optional.of(opsUser("ops-1")));

        AddRmNoteRequest request = new AddRmNoteRequest();
        request.setNote("Called, will follow up next week");

        RmNoteResponse response = rmCaseService.addNote("ops-1", "profile-1", request);

        assertThat(response.getId()).isEqualTo("note-1");
        assertThat(response.getNote()).isEqualTo("Called, will follow up next week");
        assertThat(response.getOpsUserEmail()).isEqualTo("ops1@example.com");
    }

    @Test
    void listNotesReturnsInOrder() {
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile()));
        RmNote note1 = RmNote.builder().id("note-1").profileId("profile-1").opsUserId("ops-1").note("first").build();
        when(rmNoteRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of(note1));
        when(userRepository.findById("ops-1")).thenReturn(Optional.of(opsUser("ops-1")));

        List<RmNoteResponse> notes = rmCaseService.listNotes("profile-1", PageRequest.of(0, 20)).getContent();

        assertThat(notes).hasSize(1);
        assertThat(notes.get(0).getNote()).isEqualTo("first");
    }
}
