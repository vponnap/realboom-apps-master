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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfilePhotoServiceTest {

    @Mock
    private ProfileService profileService;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private ProfileVisibilityService profileVisibilityService;

    @Mock
    private PhotoBlurService photoBlurService;

    @Mock
    private OperationalSettingsService operationalSettingsService;

    @Mock
    private com.matrimonial.api.service.workflow.PhotoVerificationFlow photoVerificationFlow;

    private ProfilePhotoService profilePhotoService;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(operationalSettingsService.maxPhotoSizeBytes()).thenReturn(5L * 1024 * 1024);
        org.mockito.Mockito.lenient().when(operationalSettingsService.maxPhotosPerProfile()).thenReturn(6);
        profilePhotoService = new ProfilePhotoService(profileService, profileRepository, fileStorageService,
                profileVisibilityService, photoBlurService, operationalSettingsService, photoVerificationFlow, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    private Profile profileWithPhotos(String userId, List<String> photoIds) {
        return profileWithPhotos(userId, photoIds, DomainEnums.ReviewStatus.APPROVED);
    }

    private Profile profileWithPhotos(String userId, List<String> photoIds, DomainEnums.ReviewStatus reviewStatus) {
        return Profile.builder().id("profile-" + userId).userId(userId).photoIds(new ArrayList<>(photoIds))
                .reviewStatus(reviewStatus).build();
    }

    @Test
    void uploadPhotoSucceedsForValidJpeg() {
        Profile profile = profileWithPhotos("user-1", List.of());
        MultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "fake-bytes".getBytes());

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(fileStorageService.store(any(), eq("image/jpeg"), eq("user-1"), eq(com.matrimonial.api.service.storage.DmsUploadPurpose.PROFILE_PHOTO))).thenReturn("media-1");

        String photoId = profilePhotoService.uploadPhoto("user-1", file);

        assertThat(photoId).isEqualTo("media-1");
        assertThat(profile.getPhotoIds()).containsExactly("media-1");
        verify(profileRepository).save(profile);
    }

    @Test
    void uploadPhotoRejectsUnsupportedContentType() {
        Profile profile = profileWithPhotos("user-2", List.of());
        MultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", "fake".getBytes());

        assertThatThrownBy(() -> profilePhotoService.uploadPhoto("user-2", file))
                .isInstanceOf(InvalidPhotoException.class);
    }

    @Test
    void uploadPhotoRejectsFileOverSizeLimit() {
        byte[] oversized = new byte[6 * 1024 * 1024];
        MultipartFile file = new MockMultipartFile("file", "big.jpg", "image/jpeg", oversized);

        assertThatThrownBy(() -> profilePhotoService.uploadPhoto("user-3", file))
                .isInstanceOf(InvalidPhotoException.class);
    }

    @Test
    void uploadPhotoRejectsWhenMaxPhotosReached() {
        Profile profile = profileWithPhotos("user-4", List.of("p1", "p2", "p3", "p4", "p5", "p6"));
        MultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "bytes".getBytes());

        when(profileService.findOwnProfileOrThrow("user-4")).thenReturn(profile);

        assertThatThrownBy(() -> profilePhotoService.uploadPhoto("user-4", file))
                .isInstanceOf(MaxPhotosExceededException.class);
    }

    @Test
    void getPhotoReturnsFullResolutionForOwnPhoto() {
        Profile profile = profileWithPhotos("user-5", List.of("media-5"));
        when(profileRepository.findById("profile-user-5")).thenReturn(Optional.of(profile));
        when(profileService.findOwnProfileOrThrow("user-5")).thenReturn(profile);
        when(fileStorageService.retrieve("media-5"))
                .thenReturn(Optional.of(StoredFile.builder().content("bytes".getBytes()).contentType("image/jpeg").build()));

        StoredFile result = profilePhotoService.getPhoto("user-5", "profile-user-5", "media-5");

        assertThat(result.getContentType()).isEqualTo("image/jpeg");
        assertThat(result.getContent()).isEqualTo("bytes".getBytes());
        verify(photoBlurService, never()).blur(any());
    }

    @Test
    void getPhotoThrowsWhenPhotoNotInProfilesList() {
        Profile profile = profileWithPhotos("user-6", List.of("media-other"));
        when(profileRepository.findById("profile-user-6")).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> profilePhotoService.getPhoto("user-6", "profile-user-6", "media-not-owned"))
                .isInstanceOf(PhotoNotFoundException.class);
    }

    @Test
    void getPhotoThrowsWhenTargetProfileNotApproved() {
        Profile target = profileWithPhotos("user-7", List.of("media-7"), DomainEnums.ReviewStatus.PENDING_REVIEW);
        Profile viewer = profileWithPhotos("user-8", List.of());
        when(profileRepository.findById("profile-user-7")).thenReturn(Optional.of(target));
        when(profileService.findOwnProfileOrThrow("user-8")).thenReturn(viewer);

        assertThatThrownBy(() -> profilePhotoService.getPhoto("user-8", "profile-user-7", "media-7"))
                .isInstanceOf(PhotoNotFoundException.class);
    }

    @Test
    void getPhotoThrowsWhenViewerIsBlocked() {
        Profile target = profileWithPhotos("user-9", List.of("media-9"));
        Profile viewer = profileWithPhotos("user-10", List.of());
        when(profileRepository.findById("profile-user-9")).thenReturn(Optional.of(target));
        when(profileService.findOwnProfileOrThrow("user-10")).thenReturn(viewer);
        when(profileVisibilityService.isBlocked("profile-user-9", "profile-user-10")).thenReturn(true);

        assertThatThrownBy(() -> profilePhotoService.getPhoto("user-10", "profile-user-9", "media-9"))
                .isInstanceOf(PhotoNotFoundException.class);
    }

    @Test
    void getPhotoReturnsBlurredWhenNoMutualMatch() {
        Profile target = profileWithPhotos("user-11", List.of("media-11"));
        Profile viewer = profileWithPhotos("user-12", List.of());
        when(profileRepository.findById("profile-user-11")).thenReturn(Optional.of(target));
        when(profileService.findOwnProfileOrThrow("user-12")).thenReturn(viewer);
        when(profileVisibilityService.isBlocked("profile-user-11", "profile-user-12")).thenReturn(false);
        when(profileVisibilityService.isMutualMatch("profile-user-11", "profile-user-12")).thenReturn(false);
        when(fileStorageService.retrieve("media-11"))
                .thenReturn(Optional.of(StoredFile.builder().content("real-bytes".getBytes()).contentType("image/jpeg").build()));
        when(photoBlurService.blur("real-bytes".getBytes())).thenReturn("blurred-bytes".getBytes());

        StoredFile result = profilePhotoService.getPhoto("user-12", "profile-user-11", "media-11");

        assertThat(result.getContent()).isEqualTo("blurred-bytes".getBytes());
        assertThat(result.getContentType()).isEqualTo(PhotoBlurService.BLURRED_CONTENT_TYPE);
    }

    @Test
    void getPhotoReturnsFullResolutionWhenMutualMatchExists() {
        Profile target = profileWithPhotos("user-13", List.of("media-13"));
        Profile viewer = profileWithPhotos("user-14", List.of());
        when(profileRepository.findById("profile-user-13")).thenReturn(Optional.of(target));
        when(profileService.findOwnProfileOrThrow("user-14")).thenReturn(viewer);
        when(profileVisibilityService.isBlocked("profile-user-13", "profile-user-14")).thenReturn(false);
        when(profileVisibilityService.isMutualMatch("profile-user-13", "profile-user-14")).thenReturn(true);
        when(fileStorageService.retrieve("media-13"))
                .thenReturn(Optional.of(StoredFile.builder().content("real-bytes".getBytes()).contentType("image/jpeg").build()));

        StoredFile result = profilePhotoService.getPhoto("user-14", "profile-user-13", "media-13");

        assertThat(result.getContent()).isEqualTo("real-bytes".getBytes());
        assertThat(result.getContentType()).isEqualTo("image/jpeg");
        verify(photoBlurService, never()).blur(any());
    }

    @Test
    void deletePhotoRemovesFromProfileAndStorage() {
        Profile profile = profileWithPhotos("user-7", List.of("media-7"));
        when(profileService.findOwnProfileOrThrow("user-7")).thenReturn(profile);

        profilePhotoService.deletePhoto("user-7", "media-7");

        assertThat(profile.getPhotoIds()).isEmpty();
        verify(profileRepository).save(profile);
        verify(fileStorageService).delete("media-7");
    }

    /** "Primary" is just position 0 in photoIds - every caller that needs one picture takes the first. */
    @Test
    void makePrimaryPhotoMovesItToTheFrontKeepingTheOthers() {
        Profile profile = profileWithPhotos("user-9", List.of("media-a", "media-b", "media-c"));
        when(profileService.findOwnProfileOrThrow("user-9")).thenReturn(profile);

        profilePhotoService.makePrimaryPhoto("user-9", "media-c");

        assertThat(profile.getPhotoIds()).containsExactly("media-c", "media-a", "media-b");
        verify(profileRepository).save(profile);
    }

    /** Promoting the photo that is already primary must not duplicate or drop it. */
    @Test
    void makePrimaryPhotoIsANoOpForThePhotoAlreadyFirst() {
        Profile profile = profileWithPhotos("user-10", List.of("media-a", "media-b"));
        when(profileService.findOwnProfileOrThrow("user-10")).thenReturn(profile);

        profilePhotoService.makePrimaryPhoto("user-10", "media-a");

        assertThat(profile.getPhotoIds()).containsExactly("media-a", "media-b");
    }

    /** Reordering must never touch stored bytes - only delete does that. */
    @Test
    void makePrimaryPhotoDoesNotTouchStorage() {
        Profile profile = profileWithPhotos("user-11", List.of("media-a", "media-b"));
        when(profileService.findOwnProfileOrThrow("user-11")).thenReturn(profile);

        profilePhotoService.makePrimaryPhoto("user-11", "media-b");

        verify(fileStorageService, never()).delete(any());
    }

    @Test
    void makePrimaryPhotoThrowsWhenPhotoNotOwned() {
        Profile profile = profileWithPhotos("user-12", List.of("media-a"));
        when(profileService.findOwnProfileOrThrow("user-12")).thenReturn(profile);

        assertThatThrownBy(() -> profilePhotoService.makePrimaryPhoto("user-12", "media-unknown"))
                .isInstanceOf(PhotoNotFoundException.class);
    }

    @Test
    void deletePhotoThrowsWhenPhotoNotOwned() {
        Profile profile = profileWithPhotos("user-8", List.of("media-8"));
        when(profileService.findOwnProfileOrThrow("user-8")).thenReturn(profile);

        assertThatThrownBy(() -> profilePhotoService.deletePhoto("user-8", "media-unknown"))
                .isInstanceOf(PhotoNotFoundException.class);
    }
}
