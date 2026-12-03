package com.matrimonial.api.service.interest;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.MutualMatchResponse;
import com.matrimonial.api.exception.InvalidMutualMatchStateException;
import com.matrimonial.api.exception.MutualMatchAccessDeniedException;
import com.matrimonial.api.exception.MutualMatchNotFoundException;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MutualMatchServiceTest {

    @Mock
    private MutualMatchRepository mutualMatchRepository;

    @Mock
    private ProfileRepository profileRepository;

    private MutualMatchService mutualMatchService;

    @BeforeEach
    void setUp() {
        mutualMatchService = new MutualMatchService(mutualMatchRepository, profileRepository);
    }

    private Profile profile(String id, String name) {
        return Profile.builder().id(id).fullName(name).build();
    }

    @Test
    void createOrReactivateCreatesNewActiveMatchWhenNoneExists() {
        when(mutualMatchRepository.findByProfileAIdAndProfileBId("profile-1", "profile-2")).thenReturn(Optional.empty());

        mutualMatchService.createOrReactivate("profile-2", "profile-1", "interest-1");

        verify(mutualMatchRepository).save(argThat(match ->
                match.getProfileAId().equals("profile-1")
                        && match.getProfileBId().equals("profile-2")
                        && match.getOriginInterestId().equals("interest-1")
                        && match.getStatus() == DomainEnums.MutualMatchStatus.ACTIVE));
    }

    @Test
    void createOrReactivateIsNoOpWhenAlreadyActive() {
        MutualMatch active = MutualMatch.builder().id("match-1").profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.ACTIVE).build();
        when(mutualMatchRepository.findByProfileAIdAndProfileBId("profile-1", "profile-2")).thenReturn(Optional.of(active));

        mutualMatchService.createOrReactivate("profile-1", "profile-2", "interest-2");

        verify(mutualMatchRepository, never()).save(any());
    }

    @Test
    void createOrReactivateFlipsUnmatchedBackToActive() {
        MutualMatch unmatched = MutualMatch.builder().id("match-1").profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.UNMATCHED)
                .unmatchedAt(Instant.now()).unmatchedByProfileId("profile-1").build();
        when(mutualMatchRepository.findByProfileAIdAndProfileBId("profile-1", "profile-2")).thenReturn(Optional.of(unmatched));

        mutualMatchService.createOrReactivate("profile-2", "profile-1", "interest-3");

        assertThat(unmatched.getStatus()).isEqualTo(DomainEnums.MutualMatchStatus.ACTIVE);
        assertThat(unmatched.getUnmatchedAt()).isNull();
        assertThat(unmatched.getUnmatchedByProfileId()).isNull();
        verify(mutualMatchRepository).save(unmatched);
    }

    @Test
    void isActiveMatchTrueRegardlessOfArgumentOrder() {
        MutualMatch active = MutualMatch.builder().status(DomainEnums.MutualMatchStatus.ACTIVE).build();
        when(mutualMatchRepository.findByProfileAIdAndProfileBId("profile-1", "profile-2")).thenReturn(Optional.of(active));

        assertThat(mutualMatchService.isActiveMatch("profile-2", "profile-1")).isTrue();
    }

    @Test
    void isActiveMatchFalseWhenUnmatched() {
        MutualMatch unmatched = MutualMatch.builder().status(DomainEnums.MutualMatchStatus.UNMATCHED).build();
        when(mutualMatchRepository.findByProfileAIdAndProfileBId("profile-1", "profile-2")).thenReturn(Optional.of(unmatched));

        assertThat(mutualMatchService.isActiveMatch("profile-1", "profile-2")).isFalse();
    }

    @Test
    void hasActiveMatchTrueWhenAnyMatchIsActive() {
        MutualMatch active = MutualMatch.builder().profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.ACTIVE).build();
        when(mutualMatchRepository.findByProfileAIdOrProfileBId("profile-1", "profile-1")).thenReturn(List.of(active));

        assertThat(mutualMatchService.hasActiveMatch("profile-1")).isTrue();
    }

    @Test
    void listMatchesResolvesOtherPartyForViewer() {
        Profile other = profile("profile-2", "Bob");
        MutualMatch match = MutualMatch.builder().id("match-1").profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.ACTIVE).createdAt(Instant.now()).build();

        when(mutualMatchRepository.findByProfileAIdOrProfileBId("profile-1", "profile-1")).thenReturn(List.of(match));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(other));

        List<MutualMatchResponse> result = mutualMatchService.listMatches("profile-1");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getOtherProfileId()).isEqualTo("profile-2");
        assertThat(result.get(0).getOtherProfileFullName()).isEqualTo("Bob");
    }

    @Test
    void unmatchSucceedsForParticipantOnActiveMatch() {
        MutualMatch active = MutualMatch.builder().id("match-1").profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.ACTIVE).createdAt(Instant.now()).build();

        when(mutualMatchRepository.findById("match-1")).thenReturn(Optional.of(active));
        when(mutualMatchRepository.save(any(MutualMatch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(profile("profile-2", "Bob")));

        MutualMatchResponse response = mutualMatchService.unmatch("profile-1", "match-1");

        assertThat(response.getStatus()).isEqualTo(DomainEnums.MutualMatchStatus.UNMATCHED);
        assertThat(active.getUnmatchedByProfileId()).isEqualTo("profile-1");
        assertThat(active.getUnmatchedAt()).isNotNull();
    }

    @Test
    void unmatchRejectsWhenActorNotParticipant() {
        MutualMatch active = MutualMatch.builder().id("match-1").profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.ACTIVE).build();

        when(mutualMatchRepository.findById("match-1")).thenReturn(Optional.of(active));

        assertThatThrownBy(() -> mutualMatchService.unmatch("profile-3", "match-1"))
                .isInstanceOf(MutualMatchAccessDeniedException.class);
    }

    @Test
    void unmatchRejectsWhenAlreadyUnmatched() {
        MutualMatch unmatched = MutualMatch.builder().id("match-1").profileAId("profile-1").profileBId("profile-2")
                .status(DomainEnums.MutualMatchStatus.UNMATCHED).build();

        when(mutualMatchRepository.findById("match-1")).thenReturn(Optional.of(unmatched));

        assertThatThrownBy(() -> mutualMatchService.unmatch("profile-1", "match-1"))
                .isInstanceOf(InvalidMutualMatchStateException.class);
    }

    @Test
    void unmatchThrowsWhenMatchMissing() {
        when(mutualMatchRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mutualMatchService.unmatch("profile-1", "missing"))
                .isInstanceOf(MutualMatchNotFoundException.class);
    }
}
