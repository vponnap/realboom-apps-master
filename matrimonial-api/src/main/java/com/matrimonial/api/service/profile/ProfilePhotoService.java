package com.matrimonial.api.service.profile;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.exception.InvalidPhotoException;
import com.matrimonial.api.exception.MaxPhotosExceededException;
import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.service.storage.PhotoBlurService;
import com.matrimonial.api.service.storage.StoredFile;
import com.matrimonial.api.service.workflow.PhotoVerificationFlow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProfilePhotoService {

    private final ProfileService profileService;
    private final ProfileRepository profileRepository;
    private final FileStorageService fileStorageService;
    private final ProfileVisibilityService profileVisibilityService;
    private final PhotoBlurService photoBlurService;
    private final OperationalSettingsService operationalSettingsService;
    private final PhotoVerificationFlow photoVerificationFlow;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public String uploadPhoto(String userId, MultipartFile file) {
        validateFile(file);

        Profile profile = profileService.findOwnProfileOrThrow(userId);
        List<String> photoIds = new ArrayList<>(profile.getPhotoIds());
        int maxPhotosPerProfile = operationalSettingsService.maxPhotosPerProfile();
        if (photoIds.size() >= maxPhotosPerProfile) {
            throw new MaxPhotosExceededException(maxPhotosPerProfile);
        }

        String fileRef;
        try {
            fileRef = fileStorageService.store(file.getBytes(), file.getContentType(), userId,
                    com.matrimonial.api.service.storage.DmsUploadPurpose.PROFILE_PHOTO);
        } catch (java.io.IOException e) {
            throw new InvalidPhotoException("Could not read the uploaded file", "INVALID_PHOTO.unreadableFile");
        }

        photoIds.add(fileRef);
        profile.setPhotoIds(photoIds);
        profile.setUpdatedAt(Instant.now());
        profileRepository.save(profile);
        photoVerificationFlow.submit(fileRef);

        return fileRef;
    }

    public StoredFile getPhoto(String viewerUserId, String profileId, String photoId) {
        Profile profile = profileRepository.findById(profileId).orElseThrow(PhotoNotFoundException::new);
        if (!profile.getPhotoIds().contains(photoId)) {
            throw new PhotoNotFoundException();
        }

        Profile viewer = profileService.findOwnProfileOrThrow(viewerUserId);
        boolean isOwner = viewer.getId().equals(profile.getId());

        if (!isOwner) {
            if (!organizationVisibility.canSee(viewerUserId, profile)) {
                throw new PhotoNotFoundException();
            }
            // Not found, not "pending"/"rejected"/"blocked" - don't leak that the profile
            // exists, same reasoning as the equivalent gates on GET /profiles/{id}.
            if (profile.getReviewStatus() != DomainEnums.ReviewStatus.APPROVED) {
                throw new PhotoNotFoundException();
            }
            if (profileVisibilityService.isBlocked(profile.getId(), viewer.getId())) {
                throw new PhotoNotFoundException();
            }
        }

        StoredFile stored = fileStorageService.retrieve(photoId).orElseThrow(PhotoNotFoundException::new);

        if (isOwner || profileVisibilityService.isMutualMatch(profile.getId(), viewer.getId())) {
            return stored;
        }

        byte[] blurred = photoBlurService.blur(stored.getContent());
        return StoredFile.builder().content(blurred).contentType(PhotoBlurService.BLURRED_CONTENT_TYPE).build();
    }

    /**
     * Makes one photo the profile's main one by moving it to the front of photoIds.
     *
     * "Primary" has always been implicit in this codebase - every caller that needs one
     * picture takes photoIds.first - so this reorders the existing list rather than adding a
     * primaryPhotoId field. That keeps one source of truth (no way for a stored primary id to
     * drift out of the list it points into) and needs no schema change on either backend.
     */
    public void makePrimaryPhoto(String userId, String photoId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        List<String> photoIds = new ArrayList<>(profile.getPhotoIds());
        if (!photoIds.remove(photoId)) {
            throw new PhotoNotFoundException();
        }

        photoIds.add(0, photoId);
        profile.setPhotoIds(photoIds);
        profile.setUpdatedAt(Instant.now());
        profileRepository.save(profile);
    }

    public void deletePhoto(String userId, String photoId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        List<String> photoIds = new ArrayList<>(profile.getPhotoIds());
        if (!photoIds.remove(photoId)) {
            throw new PhotoNotFoundException();
        }

        profile.setPhotoIds(photoIds);
        profile.setUpdatedAt(Instant.now());
        profileRepository.save(profile);
        fileStorageService.delete(photoId);
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidPhotoException("No file was uploaded", "INVALID_PHOTO.noFile");
        }
        if (!ProfileConstants.ALLOWED_PHOTO_CONTENT_TYPES.contains(file.getContentType())) {
            throw new InvalidPhotoException("Only JPEG, PNG, or WEBP images are allowed", "INVALID_PHOTO.unsupportedType");
        }
        long maxPhotoSizeBytes = operationalSettingsService.maxPhotoSizeBytes();
        if (file.getSize() > maxPhotoSizeBytes) {
            long maxMb = maxPhotoSizeBytes / (1024 * 1024);
            throw new InvalidPhotoException("Photo must not exceed " + maxMb + "MB", "INVALID_PHOTO.tooLarge", new Object[]{maxMb});
        }
    }
}
