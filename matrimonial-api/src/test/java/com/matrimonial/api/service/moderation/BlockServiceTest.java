package com.matrimonial.api.service.moderation;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.BlockedProfileResponse;
import com.matrimonial.api.exception.InvalidBlockException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.profile.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
class BlockServiceTest {

    @Mock
    private BlockRepository blockRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;

    private BlockService blockService;

    @BeforeEach
    void setUp() {
        blockService = new BlockService(blockRepository, profileRepository, profileService, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    @Test
    void blockProfileSavesNewBlock() {
        Profile viewer = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(Profile.builder().id("profile-2").build()));
        when(blockRepository.existsByBlockerProfileIdAndBlockedProfileId("profile-1", "profile-2")).thenReturn(false);

        blockService.blockProfile("user-1", "profile-2");

        ArgumentCaptor<Block> captor = ArgumentCaptor.forClass(Block.class);
        verify(blockRepository).save(captor.capture());
        assertThat(captor.getValue().getBlockerProfileId()).isEqualTo("profile-1");
        assertThat(captor.getValue().getBlockedProfileId()).isEqualTo("profile-2");
    }

    @Test
    void blockProfileIsIdempotentWhenAlreadyBlocked() {
        Profile viewer = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(Profile.builder().id("profile-2").build()));
        when(blockRepository.existsByBlockerProfileIdAndBlockedProfileId("profile-1", "profile-2")).thenReturn(true);

        blockService.blockProfile("user-1", "profile-2");

        verify(blockRepository, never()).save(any());
    }

    @Test
    void blockProfileRejectsSelfBlock() {
        Profile viewer = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);

        assertThatThrownBy(() -> blockService.blockProfile("user-1", "profile-1"))
                .isInstanceOf(InvalidBlockException.class);

        verify(blockRepository, never()).save(any());
    }

    @Test
    void blockProfileThrowsWhenTargetMissing() {
        Profile viewer = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> blockService.blockProfile("user-1", "missing"))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void unblockProfileDeletesTheBlock() {
        Profile viewer = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);

        blockService.unblockProfile("user-1", "profile-2");

        verify(blockRepository).deleteByBlockerProfileIdAndBlockedProfileId("profile-1", "profile-2");
    }

    @Test
    void listBlockedReturnsBlockedProfilesWithNames() {
        Profile viewer = Profile.builder().id("profile-1").build();
        Block block = Block.builder().blockerProfileId("profile-1").blockedProfileId("profile-2").createdAt(Instant.now()).build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(blockRepository.findByBlockerProfileId("profile-1")).thenReturn(List.of(block));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(Profile.builder().id("profile-2").fullName("Bob").build()));

        List<BlockedProfileResponse> result = blockService.listBlocked("user-1");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getProfileId()).isEqualTo("profile-2");
        assertThat(result.get(0).getFullName()).isEqualTo("Bob");
    }
}
