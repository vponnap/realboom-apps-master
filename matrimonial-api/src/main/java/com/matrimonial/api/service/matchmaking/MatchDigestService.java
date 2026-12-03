package com.matrimonial.api.service.matchmaking;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.MatchDigestSummaryResponse;
import com.matrimonial.api.dto.MatchResponse;
import com.matrimonial.api.repository.PreferenceRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.service.notification.NotificationService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.interest.MutualMatchService;
import com.matrimonial.api.service.matching.MatchingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * "Today's matches" digest emails - ops-triggered (POST /api/v1/matrimony/ops/matchmaking/digests/send),
 * not a scheduled job, per the agreed scope. Reuses MatchingService's exact scoring, just
 * iterating every eligible profile instead of one at a time from a customer request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MatchDigestService {

    private final ProfileRepository profileRepository;
    private final PreferenceRepository preferenceRepository;
    private final UserRepository userRepository;
    private final MutualMatchService mutualMatchService;
    private final MatchingService matchingService;
    private final NotificationService notificationService;
    private final LocalizationService localizationService;
    private final OperationalSettingsService operationalSettingsService;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public MatchDigestSummaryResponse sendDigests() {
        ProfileSearchCriteria criteria = ProfileSearchCriteria.builder()
                .reviewStatus(DomainEnums.ReviewStatus.APPROVED)
                .build();
        List<Profile> profiles = profileRepository.search(criteria,
                PageRequest.of(0, operationalSettingsService.maxProfilesPerDigestRun())).getContent().stream()
                .filter(organizationVisibility::callerCanSee)
                .toList();

        int sent = 0;
        for (Profile profile : profiles) {
            if (sendDigestForProfile(profile)) {
                sent++;
            }
        }

        log.info("Match digest run: {} profiles considered, {} digests sent", profiles.size(), sent);
        return MatchDigestSummaryResponse.builder()
                .profilesConsidered(profiles.size())
                .digestsSent(sent)
                .build();
    }

    private boolean sendDigestForProfile(Profile profile) {
        // Skips a profile that's already found a mutual match - a fresh batch of suggestions
        // isn't useful to someone who already has one, and keeps this feature's scope to
        // "help people who are still looking", not a general re-engagement/marketing tool.
        if (mutualMatchService.hasActiveMatch(profile.getId())) {
            return false;
        }

        Optional<Preference> preference = preferenceRepository.findByProfileId(profile.getId());
        if (preference.isEmpty()) {
            return false;
        }

        List<MatchResponse> matches = matchingService.getMatchesForProfile(profile, preference.get());
        if (matches.isEmpty()) {
            return false;
        }

        User user = userRepository.findById(profile.getUserId()).orElse(null);
        if (user == null || user.getAccountStatus() != DomainEnums.AccountStatus.ACTIVE) {
            return false;
        }

        notificationService.sendPush(user.getId(), DomainEnums.NotificationType.NEW_MATCH,
                localizationService.message(user.getId(), "email.matchDigest.subject"),
                localizationService.message(user.getId(), "email.matchDigest.body", matches.size()), null);
        return true;
    }

}
