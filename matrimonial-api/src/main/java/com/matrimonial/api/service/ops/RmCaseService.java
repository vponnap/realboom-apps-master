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
import com.matrimonial.api.util.InMemoryPaginator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.workflow.RmCaseFlow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Ops-facing relationship-manager assignment + interaction notes ("assisted
 * matchmaking" - the RM-outreach half of it; the other half is MatchDigestService's
 * "today's matches" emails). Ops-internal tooling, so - same as the rest of the ops
 * surface - not translated; stays English-only.
 */
@Service
@RequiredArgsConstructor
public class RmCaseService {

    private final RmAssignmentRepository rmAssignmentRepository;
    private final RmNoteRepository rmNoteRepository;
    private final ProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final RmCaseFlow rmCaseFlow;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public RmAssignmentResponse assign(String callingOpsUserId, String profileId, AssignRmRequest request) {
        Profile profile = findProfileOrThrow(profileId);
        String targetOpsUserId = request.getOpsUserId() != null && !request.getOpsUserId().isBlank()
                ? request.getOpsUserId() : callingOpsUserId;

        User targetOpsUser = userRepository.findById(targetOpsUserId)
                .orElseThrow(() -> new InvalidRmAssignmentException("User " + targetOpsUserId
                        + " has not signed in to the matrimony app yet, so they cannot be assigned until they do"));
        if (!targetOpsUser.getRoles().contains(DomainEnums.Role.OPS)) {
            throw new InvalidRmAssignmentException("User " + targetOpsUserId + " is not an OPS-role account");
        }

        RmAssignment saved = upsertAssignment(profileId, targetOpsUserId);
        return toResponse(saved, profile, targetOpsUser);
    }

    /**
     * Asks the workflow service to allocate a relationship manager. The answer arrives later, through
     * {@link #recordWorkflowAssignment}, once the case ticket has been allocated.
     *
     * @throws InvalidRmAssignmentException when automatic allocation is switched off or the workflow service is unreachable
     */
    public void requestAutomaticAssignment(String profileId) {
        findProfileOrThrow(profileId);
        if (!rmCaseFlow.open(profileId)) {
            throw new InvalidRmAssignmentException("Automatic allocation is not available right now - pick a relationship manager instead");
        }
    }

    /**
     * Records the relationship manager the workflow service allocated. Idempotent. The manager is trusted as UAM and the
     * workflow already vetted (they hold the RM role there), so - unlike {@link #assign} - they do not need to have
     * signed in to this app first.
     */
    public void recordWorkflowAssignment(String profileId, String opsUserId) {
        if (profileRepository.findById(profileId).isEmpty()) {
            return;
        }
        upsertAssignment(profileId, opsUserId);
    }

    private RmAssignment upsertAssignment(String profileId, String opsUserId) {
        Instant now = Instant.now();
        RmAssignment assignment = rmAssignmentRepository.findByProfileId(profileId)
                .map(existing -> {
                    existing.setOpsUserId(opsUserId);
                    existing.setUpdatedAt(now);
                    return existing;
                })
                .orElseGet(() -> RmAssignment.builder()
                        .profileId(profileId)
                        .opsUserId(opsUserId)
                        .assignedAt(now)
                        .updatedAt(now)
                        .build());
        return rmAssignmentRepository.save(assignment);
    }

    public RmAssignmentResponse getAssignment(String profileId) {
        Profile profile = findProfileOrThrow(profileId);
        RmAssignment assignment = rmAssignmentRepository.findByProfileId(profileId)
                .orElseThrow(RmAssignmentNotFoundException::new);
        User opsUser = userRepository.findById(assignment.getOpsUserId()).orElse(null);
        return toResponse(assignment, profile, opsUser);
    }

    public Page<RmAssignmentResponse> listMine(String opsUserId, Pageable pageable) {
        List<RmAssignmentResponse> all = rmAssignmentRepository.findByOpsUserId(opsUserId).stream()
                .map(assignment -> {
                    Profile profile = profileRepository.findById(assignment.getProfileId()).orElse(null);
                    User opsUser = userRepository.findById(assignment.getOpsUserId()).orElse(null);
                    return toResponse(assignment, profile, opsUser);
                })
                .toList();
        // A franchise person only sees cases of their franchises' customers, even if Ops assigned them another one.
        if (!organizationVisibility.callerFranchises().isEmpty()) {
            all = all.stream().filter(response -> profileRepository.findById(response.getProfileId())
                    .map(organizationVisibility::callerCanSee).orElse(false)).toList();
        }
        return InMemoryPaginator.paginate(all, pageable,
                java.util.Comparator.comparing(RmAssignmentResponse::getAssignedAt).reversed());
    }

    public RmNoteResponse addNote(String opsUserId, String profileId, AddRmNoteRequest request) {
        findProfileOrThrow(profileId);
        RmNote note = RmNote.builder()
                .profileId(profileId)
                .opsUserId(opsUserId)
                .note(request.getNote())
                .createdAt(Instant.now())
                .build();
        RmNote saved = rmNoteRepository.save(note);
        User opsUser = userRepository.findById(opsUserId).orElse(null);
        return toNoteResponse(saved, opsUser);
    }

    public Page<RmNoteResponse> listNotes(String profileId, Pageable pageable) {
        findProfileOrThrow(profileId);
        List<RmNoteResponse> all = rmNoteRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(note -> toNoteResponse(note, userRepository.findById(note.getOpsUserId()).orElse(null)))
                .toList();
        return InMemoryPaginator.paginate(all, pageable,
                java.util.Comparator.comparing(RmNoteResponse::getCreatedAt).reversed());
    }

    private Profile findProfileOrThrow(String profileId) {
        // A profile of another organization looks like one that does not exist (trusted service callers are not limited).
        return profileRepository.findById(profileId).filter(organizationVisibility::callerCanSee).orElseThrow(ProfileNotFoundException::new);
    }

    private RmAssignmentResponse toResponse(RmAssignment assignment, Profile profile, User opsUser) {
        return RmAssignmentResponse.builder()
                .profileId(assignment.getProfileId())
                .profileFullName(profile != null ? profile.getFullName() : null)
                .opsUserId(assignment.getOpsUserId())
                .opsUserEmail(opsUser != null ? opsUser.getEmail() : null)
                .assignedAt(assignment.getAssignedAt())
                .updatedAt(assignment.getUpdatedAt())
                .build();
    }

    private RmNoteResponse toNoteResponse(RmNote note, User opsUser) {
        return RmNoteResponse.builder()
                .id(note.getId())
                .profileId(note.getProfileId())
                .opsUserId(note.getOpsUserId())
                .opsUserEmail(opsUser != null ? opsUser.getEmail() : null)
                .note(note.getNote())
                .createdAt(note.getCreatedAt())
                .build();
    }
}
