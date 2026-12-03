package com.matrimonial.api.service.profile;

import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.exception.ProfileAlreadyExistsException;
import com.matrimonial.api.service.referral.ReferralService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfileProvisioningServiceTest {
    private ProfileService profileService;
    private ReferralService referralService;
    private com.matrimonial.api.repository.ProfileRepository profiles;
    private com.matrimonial.api.service.storage.FileStorageService storage;
    private ProfileProvisioningService service;
    private final CreateProfileRequest request = new CreateProfileRequest();

    @BeforeEach
    void setUp() {
        profileService = mock(ProfileService.class);
        referralService = mock(ReferralService.class);
        profiles = mock(com.matrimonial.api.repository.ProfileRepository.class);
        storage = mock(com.matrimonial.api.service.storage.FileStorageService.class);
        reviews = mock(com.matrimonial.api.service.ops.ProfileReviewService.class);
        settings = mock(com.matrimonial.api.service.identity.SelfRegistrationSettings.class);
        when(settings.profileReviewRequired()).thenReturn(true);
        users = mock(com.matrimonial.api.repository.UserRepository.class);
        uam = mock(com.matrimonial.api.service.identity.FranchiseLookupClient.class);
        service = new ProfileProvisioningService(profileService, referralService, profiles, storage, reviews, settings, users, uam);
    }

    private com.matrimonial.api.repository.UserRepository users;
    private com.matrimonial.api.service.identity.FranchiseLookupClient uam;

    private com.matrimonial.api.domain.User customer(String franchiseId) {
        com.matrimonial.api.domain.User user = com.matrimonial.api.domain.User.builder().id("u-1").tenantId("org-a").franchiseId(franchiseId).build();
        when(users.findById("u-1")).thenReturn(java.util.Optional.of(user));
        return user;
    }

    private static com.matrimonial.api.service.identity.FranchiseLookupClient.FranchiseLookup found(String id) {
        return new com.matrimonial.api.service.identity.FranchiseLookupClient.FranchiseLookup(true, id, "FR1", java.util.List.of());
    }

    @Test
    void aKnownFranchiseCodeTagsTheCustomerAfterTheProfileIsCreated() {
        var user = customer(null);
        ProfileResponse created = ProfileResponse.builder().id("p-1").build();
        when(profileService.createProfile("u-1", request)).thenReturn(created);
        when(uam.lookupFranchise("FR1", "org-a")).thenReturn(found("fr-1"));

        assertThat(service.provision("u-1", request, null, java.util.List.of(), " FR1 ")).isSameAs(created);

        assertThat(user.getFranchiseId()).isEqualTo("fr-1");
        verify(users).save(user);
    }

    @Test
    void anUnknownFranchiseCodeIsRejectedAndNothingIsCreated() {
        customer(null);
        when(uam.lookupFranchise("TYPO", "org-a")).thenReturn(new com.matrimonial.api.service.identity.FranchiseLookupClient.FranchiseLookup(false, null, null, null));

        assertThatThrownBy(() -> service.provision("u-1", request, null, java.util.List.of(), "TYPO"))
                .isInstanceOf(com.matrimonial.api.exception.UnknownFranchiseCodeException.class).hasMessage("Unknown franchise code");

        verify(profileService, never()).createProfile(any(), any());
        verify(users, never()).save(any());
    }

    @Test
    void aFranchiseServiceOutageIsNotASilentSkip() {
        customer(null);
        when(uam.lookupFranchise(any(), any())).thenThrow(new com.railcab.resilient.DownstreamUnavailableException("uam",
                com.railcab.resilient.DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThatThrownBy(() -> service.provision("u-1", request, null, java.util.List.of(), "FR1"))
                .isInstanceOf(com.railcab.resilient.DownstreamUnavailableException.class);

        verify(profileService, never()).createProfile(any(), any());
    }

    @Test
    void theSameExistingFranchiseIsIgnoredSilentlyAndADifferentOneIsRejected() {
        var user = customer("fr-1");
        when(profileService.createProfile("u-1", request)).thenReturn(ProfileResponse.builder().id("p-1").build());
        when(uam.lookupFranchise("FR1", "org-a")).thenReturn(found("fr-1"));
        when(uam.lookupFranchise("FR2", "org-a")).thenReturn(found("fr-2"));

        service.provision("u-1", request, null, java.util.List.of(), "FR1");
        verify(users, never()).save(any());

        assertThatThrownBy(() -> service.provision("u-1", request, null, java.util.List.of(), "FR2"))
                .isInstanceOf(com.matrimonial.api.exception.FranchiseAlreadySetException.class);
        assertThat(user.getFranchiseId()).isEqualTo("fr-1");
    }

    @Test
    void noFranchiseCodeMeansNoLookup() {
        when(profileService.createProfile("u-1", request)).thenReturn(ProfileResponse.builder().id("p-1").build());

        service.provision("u-1", request, null, java.util.List.of(), " ");
        service.provision("u-1", request, null, java.util.List.of(), null);

        org.mockito.Mockito.verifyNoInteractions(uam);
    }

    private com.matrimonial.api.service.ops.ProfileReviewService reviews;
    private com.matrimonial.api.service.identity.SelfRegistrationSettings settings;

    @Test
    void aSelfRegisteredProfileGoesLiveAtOnceWhenReviewIsSwitchedOff() {
        ProfileResponse created = ProfileResponse.builder().id("p-1")
                .reviewStatus(com.matrimonial.api.domain.DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        ProfileResponse approved = ProfileResponse.builder().id("p-1")
                .reviewStatus(com.matrimonial.api.domain.DomainEnums.ReviewStatus.APPROVED).build();
        when(settings.profileReviewRequired()).thenReturn(false);
        when(profileService.createProfile("u-1", request)).thenReturn(created);
        when(reviews.approve(eq("u-1"), eq("p-1"), any())).thenReturn(approved);

        assertThat(service.provision("u-1", request, null)).isSameAs(approved);
    }

    @Test
    void theProfileStaysInReviewWhenReviewIsRequiredOrTheShortcutFails() {
        ProfileResponse created = ProfileResponse.builder().id("p-1")
                .reviewStatus(com.matrimonial.api.domain.DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(profileService.createProfile("u-1", request)).thenReturn(created);

        assertThat(service.provision("u-1", request, null)).isSameAs(created);
        verify(reviews, never()).approve(any(), any(), any());

        when(settings.profileReviewRequired()).thenReturn(false);
        when(reviews.approve(any(), any(), any())).thenThrow(new IllegalStateException("db down"));
        assertThat(service.provision("u-1", request, null)).isSameAs(created);
    }

    @Test
    void createsTheProfileForTheAccountAndRecordsTheReferral() {
        ProfileResponse created = ProfileResponse.builder().id("p-1").build();
        when(profileService.createProfile("u-1", request)).thenReturn(created);

        assertThat(service.provision("u-1", request, "ABC12345")).isSameAs(created);

        verify(referralService).recordReferral("ABC12345", "u-1");
    }

    @Test
    void theFranchiseServiceIsToldTheFranchiseAndTheReferrerTheCustomerSignedUpWith() {
        com.matrimonial.api.service.franchise.CustomerAttributionWriter attributions =
                mock(com.matrimonial.api.service.franchise.CustomerAttributionWriter.class);
        service = new ProfileProvisioningService(profileService, referralService, profiles, storage, reviews, settings, users, uam, attributions);
        customer(null);
        when(profileService.createProfile("u-1", request)).thenReturn(ProfileResponse.builder().id("p-1").build());
        when(uam.lookupFranchise("FR1", "org-a")).thenReturn(found("fr-1"));
        when(referralService.recordReferral("ABC12345", "u-1")).thenReturn(java.util.Optional.of("referrer-1"));

        service.provision("u-1", request, "ABC12345", java.util.List.of(), "FR1");

        verify(attributions).customerSignedUp("org-a", "u-1", "fr-1", "referrer-1");
    }

    @Test
    void withNeitherCodeNothingIsAttributed() {
        com.matrimonial.api.service.franchise.CustomerAttributionWriter attributions =
                mock(com.matrimonial.api.service.franchise.CustomerAttributionWriter.class);
        service = new ProfileProvisioningService(profileService, referralService, profiles, storage, reviews, settings, users, uam, attributions);
        when(profileService.createProfile("u-1", request)).thenReturn(ProfileResponse.builder().id("p-1").build());

        service.provision("u-1", request, null);

        org.mockito.Mockito.verifyNoInteractions(attributions);
    }

    @Test
    void aProfileThatAlreadyExistsIsReportedAndNoReferralIsRecordedTwice() {
        when(profileService.createProfile("u-1", request)).thenThrow(new ProfileAlreadyExistsException());

        assertThatThrownBy(() -> service.provision("u-1", request, "ABC12345"))
                .isInstanceOf(ProfileAlreadyExistsException.class);

        verify(referralService, never()).recordReferral(any(), any());
    }

    @Test
    void aReferralThatCannotBeRecordedDoesNotFailTheApproval() {
        ProfileResponse created = ProfileResponse.builder().id("p-1").build();
        when(profileService.createProfile("u-1", request)).thenReturn(created);
        doThrow(new IllegalStateException("db down")).when(referralService).recordReferral(any(), any());

        assertThat(service.provision("u-1", request, "ABC12345")).isSameAs(created);
    }

    @Test
    void theOnboardingSelfieBecomesAVerifiedPhotoOfTheNewProfile() {
        ProfileResponse created = ProfileResponse.builder().id("p-1").build();
        when(profileService.createProfile("u-1", request)).thenReturn(created);
        when(storage.adopt("doc-1", "u-1", true)).thenReturn("media-1");
        com.matrimonial.api.domain.Profile profile = com.matrimonial.api.domain.Profile.builder().id("p-1").userId("u-1")
                .photoIds(java.util.List.of("existing")).build();
        when(profiles.findByUserId("u-1")).thenReturn(java.util.Optional.of(profile));

        service.provision("u-1", request, null, java.util.List.of("doc-1"));

        assertThat(profile.getPhotoIds()).containsExactly("existing", "media-1");
        verify(profiles).save(profile);
    }

    @Test
    void aPhotoThatCannotBeTakenOverDoesNotFailTheApprovalOrTouchTheProfile() {
        ProfileResponse created = ProfileResponse.builder().id("p-1").build();
        when(profileService.createProfile("u-1", request)).thenReturn(created);
        when(storage.adopt(any(), any(), org.mockito.ArgumentMatchers.anyBoolean())).thenThrow(new IllegalArgumentException("not an image"));

        assertThat(service.provision("u-1", request, null, java.util.List.of("doc-1"))).isSameAs(created);

        verify(profiles, never()).save(any());
    }
}
