package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.MediaSummary;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.PhotoVerificationQueueItemResponse;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ops-facing photo moderation, additive to (not a replacement for) the existing
 * profile-level review (Profile.reviewStatus) - a photo can be verified independently
 * of whether the whole profile has been approved yet. Deliberately does NOT change
 * ProfilePhotoService's existing blur/visibility gating: "verified" is a moderation
 * record ops can act on, not (yet) a new visibility gate - that would be a separate,
 * bigger decision about re-litigating already-settled photo-visibility rules.
 */
@Service
@RequiredArgsConstructor
public class PhotoVerificationService {

    private final FileStorageService fileStorageService;
    private final ProfileRepository profileRepository;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public Page<PhotoVerificationQueueItemResponse> queue(Pageable pageable) {
        Page<MediaSummary> unverified = organizationVisibility.keepVisible(fileStorageService.listUnverified(pageable), pageable,
                media -> organizationVisibility.callerCanSeeUser(media.getOwnerId()));

        List<PhotoVerificationQueueItemResponse> items = new ArrayList<>();
        for (MediaSummary media : unverified) {
            // A media row with no findable owning profile (e.g. the account was later
            // deleted) has nothing left to review it against - skip rather than error.
            // A known, pre-existing trade-off: this page can come back with fewer items
            // than requested if any of its rows get skipped this way.
            profileRepository.findByUserId(media.getOwnerId()).ifPresent(profile ->
                    items.add(toQueueItem(media, profile)));
        }
        return new PageImpl<>(items, pageable, unverified.getTotalElements());
    }

    /** A photo of another organization's member looks like a photo that does not exist. */
    private void requireVisible(String photoId) {
        // A photo that is not in the unverified queue has no owner to check (and nothing to verify).
        fileStorageService.listUnverified().stream()
                .filter(media -> media.getId().equals(photoId))
                .findFirst()
                .flatMap(media -> profileRepository.findByUserId(media.getOwnerId()))
                .ifPresent(profile -> {
                    if (!organizationVisibility.callerCanSee(profile)) {
                        throw new PhotoNotFoundException();
                    }
                });
    }

    /** True while the photo is in the unverified queue; false once verified, rejected or removed. */
    public boolean isAwaitingVerification(String photoId) {
        return fileStorageService.listUnverified().stream().anyMatch(media -> media.getId().equals(photoId));
    }

    public void verify(String reviewerUserId, String photoId) {
        requireVisible(photoId);
        fileStorageService.markVerified(photoId, reviewerUserId);
    }

    /**
     * A rejected photo is removed outright (from the profile and from storage), same as
     * a self-service delete - an unverified photo ops has judged unacceptable shouldn't
     * just sit flagged forever, it should come down.
     */
    public void reject(String photoId, String notes) {
        if (notes == null || notes.isBlank()) {
            throw new InvalidReviewDecisionException("Notes are required to reject a photo");
        }

        Profile owningProfile = findOwningProfile(photoId);
        if (!organizationVisibility.callerCanSee(owningProfile)) {
            throw new PhotoNotFoundException();
        }
        List<String> photoIds = new ArrayList<>(owningProfile.getPhotoIds());
        if (!photoIds.remove(photoId)) {
            throw new PhotoNotFoundException();
        }

        owningProfile.setPhotoIds(photoIds);
        owningProfile.setUpdatedAt(Instant.now());
        profileRepository.save(owningProfile);
        fileStorageService.delete(photoId);
    }

    private Profile findOwningProfile(String photoId) {
        return fileStorageService.listUnverified().stream()
                .filter(media -> media.getId().equals(photoId))
                .findFirst()
                .flatMap(media -> profileRepository.findByUserId(media.getOwnerId()))
                .orElseThrow(PhotoNotFoundException::new);
    }

    private PhotoVerificationQueueItemResponse toQueueItem(MediaSummary media, Profile profile) {
        return PhotoVerificationQueueItemResponse.builder()
                .photoId(media.getId())
                .profileId(profile.getId())
                .profileFullName(profile.getFullName())
                .contentType(media.getContentType())
                .sizeBytes(media.getSizeBytes())
                .createdAt(media.getCreatedAt())
                .build();
    }
}
