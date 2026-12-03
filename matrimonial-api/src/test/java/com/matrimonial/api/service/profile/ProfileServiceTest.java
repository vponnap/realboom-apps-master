package com.matrimonial.api.service.profile;


import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.PrivacySetting;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.dto.UpdateProfileRequest;
import com.matrimonial.api.exception.InvalidProfileDataException;
import com.matrimonial.api.exception.ProfileAlreadyExistsException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.PreferenceRepository;
import com.matrimonial.api.repository.PrivacySettingRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.ops.OpsNotificationService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private PreferenceRepository preferenceRepository;

    @Mock
    private PrivacySettingRepository privacySettingRepository;

    @Mock
    private ProfileVisibilityService profileVisibilityService;

    @Mock
    private ProfileViewService profileViewService;

    @Mock
    private OpsNotificationService opsNotificationService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private OperationalSettingsService operationalSettingsService;

    @Mock
    private com.matrimonial.api.service.workflow.ProfileReviewFlow profileReviewFlow;

    private ProfileService profileService;

    @Mock
    private com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(organizationVisibility.canSee(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.lenient().when(organizationVisibility.sameOrganization(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        profileService = new ProfileService(profileRepository, preferenceRepository, privacySettingRepository,
                profileVisibilityService, profileViewService, opsNotificationService, userRepository,
                fileStorageService, operationalSettingsService, profileReviewFlow, organizationVisibility,
                org.mockito.Mockito.mock(com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver.class, inv -> com.matrimonial.api.service.engagement.EngagementPolicy.selfService(null)),
                org.mockito.Mockito.mock(com.matrimonial.api.service.engagement.CustomerAgentDirectory.class));
    }

    private CreateProfileRequest validCreateRequest() {
        CreateProfileRequest request = new CreateProfileRequest();
        request.setFullName("Alice Smith");
        request.setGender(DomainEnums.Gender.FEMALE);
        request.setDateOfBirth(LocalDate.now().minusYears(25));
        request.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);
        request.setCity("Hyderabad");
        request.setDiet(DomainEnums.Diet.VEGETARIAN);
        request.setGothram("Bharadwaja");
        request.setNakshatra("Ashwini");
        request.setBodyType(DomainEnums.BodyType.ATHLETIC);
        request.setFamilyType(DomainEnums.FamilyType.NUCLEAR);
        request.setFamilyValues(DomainEnums.FamilyValues.MODERATE);
        request.setCreatedBy(DomainEnums.ProfileCreatedBy.SELF);
        return request;
    }

    @Test
    void createProfileSucceedsAndCascadesDefaults() {
        when(profileRepository.existsByUserId("user-1")).thenReturn(false);
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> {
            Profile p = invocation.getArgument(0);
            p.setId("profile-1");
            return p;
        });
        when(preferenceRepository.save(any(Preference.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(privacySettingRepository.save(any(PrivacySetting.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProfileResponse response = profileService.createProfile("user-1", validCreateRequest());

        assertThat(response.getId()).isEqualTo("profile-1");
        assertThat(response.getFullName()).isEqualTo("Alice Smith");
        assertThat(response.getDiet()).isEqualTo(DomainEnums.Diet.VEGETARIAN);
        assertThat(response.getGothram()).isEqualTo("Bharadwaja");
        assertThat(response.getNakshatra()).isEqualTo("Ashwini");
        assertThat(response.getBodyType()).isEqualTo(DomainEnums.BodyType.ATHLETIC);
        assertThat(response.getFamilyType()).isEqualTo(DomainEnums.FamilyType.NUCLEAR);
        assertThat(response.getFamilyValues()).isEqualTo(DomainEnums.FamilyValues.MODERATE);
        assertThat(response.getCreatedBy()).isEqualTo(DomainEnums.ProfileCreatedBy.SELF);
        assertThat(response.getReferralCode()).isNotBlank().hasSize(8);
        assertThat(response.getCompletionPercentage()).isGreaterThan(0);

        ArgumentCaptor<Preference> preferenceCaptor = ArgumentCaptor.forClass(Preference.class);
        verify(preferenceRepository).save(preferenceCaptor.capture());
        assertThat(preferenceCaptor.getValue().getProfileId()).isEqualTo("profile-1");
        assertThat(preferenceCaptor.getValue().getMinAge()).isEqualTo(18);
        assertThat(preferenceCaptor.getValue().getMaxAge()).isEqualTo(99);

        ArgumentCaptor<PrivacySetting> privacyCaptor = ArgumentCaptor.forClass(PrivacySetting.class);
        verify(privacySettingRepository).save(privacyCaptor.capture());
        assertThat(privacyCaptor.getValue().getProfileId()).isEqualTo("profile-1");
        assertThat(privacyCaptor.getValue().getContactInfoVisibility()).isEqualTo(DomainEnums.VisibilityLevel.MATCHES_ONLY);
    }

    /** The default, and the one that must not change by accident: every profile gets reviewed. */
    @Test
    void createProfileGoesToTheReviewQueueByDefault() {
        stubProfileCreation();

        ProfileResponse response = profileService.createProfile("user-1", validCreateRequest());

        assertThat(response.getReviewStatus()).isEqualTo(DomainEnums.ReviewStatus.PENDING_REVIEW);
        verify(opsNotificationService).notify(eq(DomainEnums.OpsNotificationType.PROFILE_PENDING_REVIEW),
                anyString(), anyString());
    }

    /** Opt-in only - see OperationalSettings.autoApproveProfiles. */
    @Test
    void createProfileIsApprovedImmediatelyWhenAutoApprovalIsOn() {
        stubProfileCreation();
        when(operationalSettingsService.autoApproveProfiles()).thenReturn(true);

        ProfileResponse response = profileService.createProfile("user-1", validCreateRequest());

        assertThat(response.getReviewStatus()).isEqualTo(DomainEnums.ReviewStatus.APPROVED);
    }

    /** Nothing is waiting in the queue, so ops must not be paged about it. */
    @Test
    void autoApprovedProfilesDoNotNotifyTheReviewQueue() {
        stubProfileCreation();
        when(operationalSettingsService.autoApproveProfiles()).thenReturn(true);

        profileService.createProfile("user-1", validCreateRequest());

        verify(opsNotificationService, never()).notify(any(), anyString(), anyString());
    }

    private void stubProfileCreation() {
        when(profileRepository.existsByUserId("user-1")).thenReturn(false);
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> {
            Profile p = invocation.getArgument(0);
            p.setId("profile-1");
            return p;
        });
        when(preferenceRepository.save(any(Preference.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(privacySettingRepository.save(any(PrivacySetting.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createProfileRetriesReferralCodeGenerationOnCollision() {
        when(profileRepository.existsByUserId("user-1")).thenReturn(false);
        when(profileRepository.existsByReferralCode(any())).thenReturn(true, true, false);
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> {
            Profile p = invocation.getArgument(0);
            p.setId("profile-1");
            return p;
        });
        when(preferenceRepository.save(any(Preference.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(privacySettingRepository.save(any(PrivacySetting.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProfileResponse response = profileService.createProfile("user-1", validCreateRequest());

        assertThat(response.getReferralCode()).isNotBlank();
        verify(profileRepository, org.mockito.Mockito.times(3)).existsByReferralCode(any());
    }

    @Test
    void createProfileThrowsWhenReferralCodeAlwaysCollides() {
        when(profileRepository.existsByUserId("user-1")).thenReturn(false);
        when(profileRepository.existsByReferralCode(any())).thenReturn(true);

        assertThatThrownBy(() -> profileService.createProfile("user-1", validCreateRequest()))
                .isInstanceOf(IllegalStateException.class);

        verify(profileRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void createProfileRejectsWhenProfileAlreadyExists() {
        when(profileRepository.existsByUserId("user-1")).thenReturn(true);

        assertThatThrownBy(() -> profileService.createProfile("user-1", validCreateRequest()))
                .isInstanceOf(ProfileAlreadyExistsException.class);

        verify(profileRepository, never()).save(any());
        verify(preferenceRepository, never()).save(any());
    }

    @Test
    void createProfileRejectsUnderageApplicant() {
        when(profileRepository.existsByUserId("user-2")).thenReturn(false);

        CreateProfileRequest request = validCreateRequest();
        request.setDateOfBirth(LocalDate.now().minusYears(16));

        assertThatThrownBy(() -> profileService.createProfile("user-2", request))
                .isInstanceOf(InvalidProfileDataException.class);

        verify(profileRepository, never()).save(any());
    }

    @Test
    void getOwnProfileReturnsExistingProfile() {
        Profile existing = Profile.builder().id("profile-3").userId("user-3").fullName("Bob").build();
        when(profileRepository.findByUserId("user-3")).thenReturn(Optional.of(existing));

        ProfileResponse response = profileService.getOwnProfile("user-3");

        assertThat(response.getFullName()).isEqualTo("Bob");
    }

    @Test
    void getOwnProfileThrowsWhenMissing() {
        when(profileRepository.findByUserId("user-4")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.getOwnProfile("user-4"))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void updateProfileUpdatesFieldsForExistingProfile() {
        Profile existing = Profile.builder()
                .id("profile-5").userId("user-5").fullName("Old Name")
                .dateOfBirth(LocalDate.now().minusYears(30))
                .build();
        when(profileRepository.findByUserId("user-5")).thenReturn(Optional.of(existing));
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFullName("New Name");
        request.setGender(DomainEnums.Gender.MALE);
        request.setDateOfBirth(LocalDate.now().minusYears(30));
        request.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);
        request.setCity("Chennai");

        ProfileResponse response = profileService.updateProfile("user-5", request);

        assertThat(response.getFullName()).isEqualTo("New Name");
        assertThat(response.getCity()).isEqualTo("Chennai");
    }

    @Test
    void updateProfileThrowsWhenNoProfileExists() {
        when(profileRepository.findByUserId("user-6")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.updateProfile("user-6", validCreateRequestAsUpdate()))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    private UpdateProfileRequest validCreateRequestAsUpdate() {
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFullName("Alice Smith");
        request.setGender(DomainEnums.Gender.FEMALE);
        request.setDateOfBirth(LocalDate.now().minusYears(25));
        request.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);
        return request;
    }

    @Test
    void getOtherProfileIncludesDetailWhenFullyVisible() {
        Profile viewer = Profile.builder().id("profile-viewer").userId("user-viewer").build();
        Profile target = Profile.builder()
                .id("profile-target").userId("user-target").fullName("Target Person")
                .dateOfBirth(LocalDate.now().minusYears(28)).aboutMe("Hello there").profession("Engineer")
                .diet(DomainEnums.Diet.VEGETARIAN).familyType(DomainEnums.FamilyType.JOINT)
                .reviewStatus(DomainEnums.ReviewStatus.APPROVED)
                .build();

        when(profileRepository.findByUserId("user-viewer")).thenReturn(Optional.of(viewer));
        when(profileRepository.findById("profile-target")).thenReturn(Optional.of(target));
        when(profileVisibilityService.isFullProfileVisible("profile-target", "profile-viewer")).thenReturn(true);

        var response = profileService.getOtherProfile("user-viewer", "profile-target");

        assertThat(response.isFullProfileVisible()).isTrue();
        assertThat(response.getAboutMe()).isEqualTo("Hello there");
        assertThat(response.getProfession()).isEqualTo("Engineer");
        assertThat(response.getAge()).isEqualTo(28);
        assertThat(response.getDiet()).isEqualTo(DomainEnums.Diet.VEGETARIAN);
        assertThat(response.getFamilyType()).isEqualTo(DomainEnums.FamilyType.JOINT);
        verify(profileViewService).recordView("profile-viewer", "profile-target");
    }

    @Test
    void getOtherProfileRedactsDetailWhenNotVisible() {
        Profile viewer = Profile.builder().id("profile-viewer2").userId("user-viewer2").build();
        Profile target = Profile.builder()
                .id("profile-target2").userId("user-target2").fullName("Target Person")
                .dateOfBirth(LocalDate.now().minusYears(28)).aboutMe("Hello there").profession("Engineer")
                .diet(DomainEnums.Diet.VEGETARIAN).familyType(DomainEnums.FamilyType.JOINT)
                .reviewStatus(DomainEnums.ReviewStatus.APPROVED)
                .build();

        when(profileRepository.findByUserId("user-viewer2")).thenReturn(Optional.of(viewer));
        when(profileRepository.findById("profile-target2")).thenReturn(Optional.of(target));
        when(profileVisibilityService.isFullProfileVisible("profile-target2", "profile-viewer2")).thenReturn(false);

        var response = profileService.getOtherProfile("user-viewer2", "profile-target2");

        assertThat(response.isFullProfileVisible()).isFalse();
        assertThat(response.getAboutMe()).isNull();
        assertThat(response.getProfession()).isNull();
        assertThat(response.getDiet()).isNull();
        assertThat(response.getFamilyType()).isNull();
        assertThat(response.getFullName()).isEqualTo("Target Person");
    }

    @Test
    void getOtherProfileThrowsWhenTargetNotApproved() {
        Profile viewer = Profile.builder().id("profile-viewer4").userId("user-viewer4").build();
        Profile target = Profile.builder().id("profile-target4").userId("user-target4").fullName("Target Person")
                .dateOfBirth(LocalDate.now().minusYears(28)).reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build();

        when(profileRepository.findByUserId("user-viewer4")).thenReturn(Optional.of(viewer));
        when(profileRepository.findById("profile-target4")).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> profileService.getOtherProfile("user-viewer4", "profile-target4"))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void getOtherProfileAllowsOwnerToViewOwnUnapprovedProfile() {
        Profile viewer = Profile.builder().id("profile-viewer5").userId("user-viewer5").fullName("Me")
                .dateOfBirth(LocalDate.now().minusYears(28)).reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build();

        when(profileRepository.findByUserId("user-viewer5")).thenReturn(Optional.of(viewer));
        when(profileRepository.findById("profile-viewer5")).thenReturn(Optional.of(viewer));

        var response = profileService.getOtherProfile("user-viewer5", "profile-viewer5");

        assertThat(response.getFullName()).isEqualTo("Me");
        verify(profileViewService, never()).recordView(any(), any());
    }

    @Test
    void getOtherProfileThrowsWhenTargetIsBlocked() {
        Profile viewer = Profile.builder().id("profile-viewer6").userId("user-viewer6").build();
        Profile target = Profile.builder().id("profile-target6").userId("user-target6").fullName("Target Person")
                .dateOfBirth(LocalDate.now().minusYears(28)).reviewStatus(DomainEnums.ReviewStatus.APPROVED).build();

        when(profileRepository.findByUserId("user-viewer6")).thenReturn(Optional.of(viewer));
        when(profileRepository.findById("profile-target6")).thenReturn(Optional.of(target));
        when(profileVisibilityService.isBlocked("profile-target6", "profile-viewer6")).thenReturn(true);

        assertThatThrownBy(() -> profileService.getOtherProfile("user-viewer6", "profile-target6"))
                .isInstanceOf(ProfileNotFoundException.class);
        verify(profileViewService, never()).recordView(any(), any());
    }

    @Test
    void toResponseComputesFullyVerifiedWhenAllThreeFlagsPass() {
        Profile profile = Profile.builder().id("profile-7").userId("user-7").fullName("Verified Person")
                .photoIds(java.util.List.of("photo-1")).build();
        User user = User.builder().id("user-7").verified(true).phoneVerified(true).build();

        when(profileRepository.findByUserId("user-7")).thenReturn(Optional.of(profile));
        when(userRepository.findById("user-7")).thenReturn(Optional.of(user));
        when(fileStorageService.hasAnyVerifiedPhoto(java.util.List.of("photo-1"))).thenReturn(true);

        ProfileResponse response = profileService.getOwnProfile("user-7");

        assertThat(response.isEmailVerified()).isTrue();
        assertThat(response.isPhoneVerified()).isTrue();
        assertThat(response.isPhotoVerified()).isTrue();
        assertThat(response.getVerificationLevel()).isEqualTo(DomainEnums.ProfileVerificationLevel.FULLY_VERIFIED);
    }

    @Test
    void toResponseComputesUnverifiedWhenUserMissing() {
        Profile profile = Profile.builder().id("profile-8").userId("user-8").fullName("No User Row").build();
        when(profileRepository.findByUserId("user-8")).thenReturn(Optional.of(profile));
        when(userRepository.findById("user-8")).thenReturn(Optional.empty());

        ProfileResponse response = profileService.getOwnProfile("user-8");

        assertThat(response.isEmailVerified()).isFalse();
        assertThat(response.isPhoneVerified()).isFalse();
        assertThat(response.getVerificationLevel()).isEqualTo(DomainEnums.ProfileVerificationLevel.UNVERIFIED);
    }

    @Test
    void getOtherProfileIncludesVerificationFlagsForTarget() {
        Profile viewer = Profile.builder().id("profile-viewer9").userId("user-viewer9").build();
        Profile target = Profile.builder().id("profile-target9").userId("user-target9").fullName("Target")
                .dateOfBirth(LocalDate.now().minusYears(28))
                .reviewStatus(DomainEnums.ReviewStatus.APPROVED).photoIds(java.util.List.of()).build();
        User targetUser = User.builder().id("user-target9").verified(true).phoneVerified(false).build();

        when(profileRepository.findByUserId("user-viewer9")).thenReturn(Optional.of(viewer));
        when(profileRepository.findById("profile-target9")).thenReturn(Optional.of(target));
        when(userRepository.findById("user-target9")).thenReturn(Optional.of(targetUser));

        var response = profileService.getOtherProfile("user-viewer9", "profile-target9");

        assertThat(response.isEmailVerified()).isTrue();
        assertThat(response.isPhoneVerified()).isFalse();
        assertThat(response.getVerificationLevel()).isEqualTo(DomainEnums.ProfileVerificationLevel.PARTIALLY_VERIFIED);
    }

    @Test
    void getOtherProfileThrowsWhenTargetMissing() {
        Profile viewer = Profile.builder().id("profile-viewer3").userId("user-viewer3").build();
        when(profileRepository.findByUserId("user-viewer3")).thenReturn(Optional.of(viewer));
        when(profileRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.getOtherProfile("user-viewer3", "missing"))
                .isInstanceOf(ProfileNotFoundException.class);
    }
}
