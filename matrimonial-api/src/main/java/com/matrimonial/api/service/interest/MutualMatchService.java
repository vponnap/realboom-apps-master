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
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * A MutualMatch is the authoritative "these two profiles are a match" record, created
 * once an Interest is accepted (see InterestService). Kept separate from Interest so that
 * unmatching can revoke match privileges (visibility, messaging) without deleting or
 * rewriting the Interest's own accept/decline history.
 *
 * Takes profile ids, not userIds, and has no ProfileService dependency: ProfileService ->
 * ProfileVisibilityService -> MutualMatchService already forms a chain, so a MutualMatchService
 * -> ProfileService edge back would be a circular bean dependency. The controller resolves
 * the caller's own profile via ProfileService before calling in.
 */
@Service
@RequiredArgsConstructor
public class MutualMatchService {

    private final MutualMatchRepository mutualMatchRepository;
    private final ProfileRepository profileRepository;

    /**
     * Creates the match on first mutual acceptance, or flips an existing UNMATCHED row
     * back to ACTIVE if these two profiles previously unmatched and have now re-accepted
     * each other's interest. Idempotent: a no-op when already ACTIVE.
     */
    public void createOrReactivate(String profileId1, String profileId2, String originInterestId) {
        String[] pair = normalize(profileId1, profileId2);
        Optional<MutualMatch> existing = mutualMatchRepository.findByProfileAIdAndProfileBId(pair[0], pair[1]);

        if (existing.isPresent()) {
            MutualMatch match = existing.get();
            if (match.getStatus() == DomainEnums.MutualMatchStatus.UNMATCHED) {
                match.setStatus(DomainEnums.MutualMatchStatus.ACTIVE);
                match.setUnmatchedAt(null);
                match.setUnmatchedByProfileId(null);
                mutualMatchRepository.save(match);
            }
            return;
        }

        mutualMatchRepository.save(MutualMatch.builder()
                .profileAId(pair[0])
                .profileBId(pair[1])
                .originInterestId(originInterestId)
                .status(DomainEnums.MutualMatchStatus.ACTIVE)
                .createdAt(Instant.now())
                .build());
    }

    public boolean isActiveMatch(String profileId1, String profileId2) {
        String[] pair = normalize(profileId1, profileId2);
        return mutualMatchRepository.findByProfileAIdAndProfileBId(pair[0], pair[1])
                .map(match -> match.getStatus() == DomainEnums.MutualMatchStatus.ACTIVE)
                .orElse(false);
    }

    public boolean hasActiveMatch(String profileId) {
        return mutualMatchRepository.findByProfileAIdOrProfileBId(profileId, profileId).stream()
                .anyMatch(match -> match.getStatus() == DomainEnums.MutualMatchStatus.ACTIVE);
    }

    /**
     * Used by InterestService to decide whether a resend cooldown applies after an
     * unmatch, timed from unmatchedAt rather than the (unrelated) Interest.updatedAt.
     */
    public Optional<MutualMatch> findBetween(String profileId1, String profileId2) {
        String[] pair = normalize(profileId1, profileId2);
        return mutualMatchRepository.findByProfileAIdAndProfileBId(pair[0], pair[1]);
    }

    public List<MutualMatchResponse> listMatches(String viewerProfileId) {
        return mutualMatchRepository.findByProfileAIdOrProfileBId(viewerProfileId, viewerProfileId).stream()
                .map(match -> toResponse(match, viewerProfileId))
                .toList();
    }

    /** Same underlying fetch as listMatches - bounded by a user's own match history. */
    public Page<MutualMatchResponse> listMatchesPage(String viewerProfileId, Pageable pageable) {
        return InMemoryPaginator.paginate(listMatches(viewerProfileId), pageable,
                java.util.Comparator.comparing(MutualMatchResponse::getCreatedAt).reversed());
    }

    public MutualMatchResponse unmatch(String viewerProfileId, String matchId) {
        MutualMatch match = mutualMatchRepository.findById(matchId).orElseThrow(MutualMatchNotFoundException::new);

        if (!match.getProfileAId().equals(viewerProfileId) && !match.getProfileBId().equals(viewerProfileId)) {
            throw new MutualMatchAccessDeniedException();
        }
        if (match.getStatus() != DomainEnums.MutualMatchStatus.ACTIVE) {
            throw new InvalidMutualMatchStateException();
        }

        match.setStatus(DomainEnums.MutualMatchStatus.UNMATCHED);
        match.setUnmatchedAt(Instant.now());
        match.setUnmatchedByProfileId(viewerProfileId);
        MutualMatch saved = mutualMatchRepository.save(match);
        return toResponse(saved, viewerProfileId);
    }

    private MutualMatchResponse toResponse(MutualMatch match, String viewerProfileId) {
        String otherProfileId = match.getProfileAId().equals(viewerProfileId) ? match.getProfileBId() : match.getProfileAId();
        Profile other = profileRepository.findById(otherProfileId).orElse(null);

        return MutualMatchResponse.builder()
                .id(match.getId())
                .otherProfileId(otherProfileId)
                .otherProfileFullName(other != null ? other.getFullName() : null)
                .otherProfilePrimaryPhotoId(primaryPhotoId(other))
                .status(match.getStatus())
                .createdAt(match.getCreatedAt())
                .unmatchedAt(match.getUnmatchedAt())
                .build();
    }

    /** First photo id, or null when the profile has none - mirrors FavoriteService. */
    private static String primaryPhotoId(Profile profile) {
        return profile == null || profile.getPhotoIds() == null || profile.getPhotoIds().isEmpty()
                ? null
                : profile.getPhotoIds().get(0);
    }

    private String[] normalize(String profileId1, String profileId2) {
        return profileId1.compareTo(profileId2) <= 0
                ? new String[] {profileId1, profileId2}
                : new String[] {profileId2, profileId1};
    }
}
