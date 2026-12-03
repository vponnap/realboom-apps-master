package com.matrimonial.api.service.profile;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PrivacySetting;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.PrivacySettingRepository;
import com.matrimonial.api.service.interest.MutualMatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileVisibilityServiceTest {

    @Mock
    private PrivacySettingRepository privacySettingRepository;

    @Mock
    private BlockRepository blockRepository;

    @Mock
    private MutualMatchService mutualMatchService;

    private ProfileVisibilityService profileVisibilityService;

    @BeforeEach
    void setUp() {
        profileVisibilityService = new ProfileVisibilityService(privacySettingRepository, blockRepository, mutualMatchService);
    }

    @Test
    void ownerCanAlwaysSeeOwnProfile() {
        boolean visible = profileVisibilityService.isFullProfileVisible("profile-1", "profile-1");

        assertThat(visible).isTrue();
    }

    @Test
    void visibleWhenTargetAllowsAll() {
        PrivacySetting setting = PrivacySetting.builder().profileId("profile-1")
                .fullProfileVisibility(DomainEnums.VisibilityLevel.ALL).build();
        when(privacySettingRepository.findByProfileId("profile-1")).thenReturn(Optional.of(setting));

        boolean visible = profileVisibilityService.isFullProfileVisible("profile-1", "profile-2");

        assertThat(visible).isTrue();
    }

    @Test
    void hiddenWhenTargetAllowsNone() {
        PrivacySetting setting = PrivacySetting.builder().profileId("profile-1")
                .fullProfileVisibility(DomainEnums.VisibilityLevel.NONE).build();
        when(privacySettingRepository.findByProfileId("profile-1")).thenReturn(Optional.of(setting));

        boolean visible = profileVisibilityService.isFullProfileVisible("profile-1", "profile-2");

        assertThat(visible).isFalse();
    }

    @Test
    void hiddenWhenMatchesOnlyAndNoActiveMatchExists() {
        PrivacySetting setting = PrivacySetting.builder().profileId("profile-1")
                .fullProfileVisibility(DomainEnums.VisibilityLevel.MATCHES_ONLY).build();
        when(privacySettingRepository.findByProfileId("profile-1")).thenReturn(Optional.of(setting));
        when(mutualMatchService.isActiveMatch("profile-1", "profile-2")).thenReturn(false);

        boolean visible = profileVisibilityService.isFullProfileVisible("profile-1", "profile-2");

        assertThat(visible).isFalse();
    }

    @Test
    void visibleWhenMatchesOnlyAndActiveMatchExists() {
        PrivacySetting setting = PrivacySetting.builder().profileId("profile-1")
                .fullProfileVisibility(DomainEnums.VisibilityLevel.MATCHES_ONLY).build();
        when(privacySettingRepository.findByProfileId("profile-1")).thenReturn(Optional.of(setting));
        when(mutualMatchService.isActiveMatch("profile-1", "profile-2")).thenReturn(true);

        boolean visible = profileVisibilityService.isFullProfileVisible("profile-1", "profile-2");

        assertThat(visible).isTrue();
    }

    @Test
    void hiddenWhenNoPrivacySettingFound() {
        when(privacySettingRepository.findByProfileId("profile-1")).thenReturn(Optional.empty());

        boolean visible = profileVisibilityService.isFullProfileVisible("profile-1", "profile-2");

        assertThat(visible).isFalse();
    }

    @Test
    void isBlockedTrueWhenForwardBlockExists() {
        when(blockRepository.existsByBlockerProfileIdAndBlockedProfileId("profile-1", "profile-2")).thenReturn(true);

        assertThat(profileVisibilityService.isBlocked("profile-1", "profile-2")).isTrue();
    }

    @Test
    void isBlockedTrueWhenReverseBlockExists() {
        when(blockRepository.existsByBlockerProfileIdAndBlockedProfileId("profile-1", "profile-2")).thenReturn(false);
        when(blockRepository.existsByBlockerProfileIdAndBlockedProfileId("profile-2", "profile-1")).thenReturn(true);

        assertThat(profileVisibilityService.isBlocked("profile-1", "profile-2")).isTrue();
    }

    @Test
    void isBlockedFalseWhenNeitherDirectionExists() {
        assertThat(profileVisibilityService.isBlocked("profile-1", "profile-2")).isFalse();
    }

    @Test
    void blockedRelatedProfileIdsResolvesTheOtherSideOfEachBlock() {
        Block asBlocker = Block.builder().blockerProfileId("profile-1").blockedProfileId("profile-2").build();
        Block asBlocked = Block.builder().blockerProfileId("profile-3").blockedProfileId("profile-1").build();
        when(blockRepository.findByBlockerProfileIdOrBlockedProfileId("profile-1", "profile-1"))
                .thenReturn(List.of(asBlocker, asBlocked));

        Set<String> related = profileVisibilityService.blockedRelatedProfileIds("profile-1");

        assertThat(related).containsExactlyInAnyOrder("profile-2", "profile-3");
    }
}
