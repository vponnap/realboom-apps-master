package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.MediaSummary;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.storage.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PhotoVerificationServiceTest {

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private ProfileRepository profileRepository;

    private PhotoVerificationService photoVerificationService;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        photoVerificationService = new PhotoVerificationService(fileStorageService, profileRepository, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    private MediaSummary media(String id, String ownerId, Instant createdAt) {
        return MediaSummary.builder().id(id).ownerId(ownerId).contentType("image/jpeg")
                .sizeBytes(1024).verified(false).createdAt(createdAt).build();
    }

    private Profile profile(String id, String userId, String fullName, List<String> photoIds) {
        return Profile.builder().id(id).userId(userId).fullName(fullName).photoIds(photoIds).build();
    }

    @Test
    void queueReturnsUnverifiedPhotosWithOwningProfile() {
        Instant now = Instant.now();
        when(fileStorageService.listUnverified(any(PageRequest.class))).thenReturn(new PageImpl<>(List.of(
                media("photo-1", "user-1", now.minusSeconds(10)),
                media("photo-2", "user-2", now))));
        when(profileRepository.findByUserId("user-1")).thenReturn(Optional.of(
                profile("profile-1", "user-1", "Priya", List.of("photo-1"))));
        when(profileRepository.findByUserId("user-2")).thenReturn(Optional.of(
                profile("profile-2", "user-2", "Rahul", List.of("photo-2"))));

        var result = photoVerificationService.queue(PageRequest.of(0, 20)).getContent();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getPhotoId()).isEqualTo("photo-1");
        assertThat(result.get(0).getProfileFullName()).isEqualTo("Priya");
        assertThat(result.get(1).getPhotoId()).isEqualTo("photo-2");
    }

    @Test
    void queueSkipsMediaWithNoFindableOwningProfile() {
        when(fileStorageService.listUnverified(any(PageRequest.class))).thenReturn(new PageImpl<>(List.of(media("photo-1", "orphan-user", Instant.now()))));
        when(profileRepository.findByUserId("orphan-user")).thenReturn(Optional.empty());

        var result = photoVerificationService.queue(PageRequest.of(0, 20)).getContent();

        assertThat(result).isEmpty();
    }

    @Test
    void verifyDelegatesToFileStorageService() {
        photoVerificationService.verify("ops-user-1", "photo-1");

        verify(fileStorageService).markVerified("photo-1", "ops-user-1");
    }

    @Test
    void rejectRequiresNotes() {
        assertThatThrownBy(() -> photoVerificationService.reject("photo-1", "  "))
                .isInstanceOf(InvalidReviewDecisionException.class);

        verify(fileStorageService, never()).delete(any());
    }

    @Test
    void rejectRemovesPhotoFromProfileAndDeletesMedia() {
        when(fileStorageService.listUnverified()).thenReturn(List.of(media("photo-1", "user-1", Instant.now())));
        Profile profile = profile("profile-1", "user-1", "Priya", new java.util.ArrayList<>(List.of("photo-1", "photo-2")));
        when(profileRepository.findByUserId("user-1")).thenReturn(Optional.of(profile));

        photoVerificationService.reject("photo-1", "Inappropriate content");

        ArgumentCaptor<Profile> captor = ArgumentCaptor.forClass(Profile.class);
        verify(profileRepository).save(captor.capture());
        assertThat(captor.getValue().getPhotoIds()).containsExactly("photo-2");
        verify(fileStorageService).delete("photo-1");
    }

    @Test
    void rejectThrowsWhenPhotoNotFound() {
        when(fileStorageService.listUnverified()).thenReturn(List.of());

        assertThatThrownBy(() -> photoVerificationService.reject("missing-photo", "Some notes"))
                .isInstanceOf(PhotoNotFoundException.class);
    }
}
