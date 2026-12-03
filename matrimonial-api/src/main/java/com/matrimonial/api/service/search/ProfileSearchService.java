package com.matrimonial.api.service.search;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.SearchRequest;
import com.matrimonial.api.dto.SearchResultResponse;
import com.matrimonial.api.exception.PremiumSearchFilterException;
import com.matrimonial.api.exception.SearchUnavailableException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.payment.ProfileBoostService;
import com.matrimonial.api.service.payment.SubscriptionService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import com.matrimonial.api.util.AgeCalculator;
import com.railcab.resilient.DownstreamUnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Member search over Rider_SearchAPI. The index does the filtering and paging; this service adds what only this app knows:
 * the viewer's own profile and anyone blocked either way are left out, filters that need a subscription are refused for a
 * non-subscriber, and boosted profiles rank first within the page.
 */
@Service
@lombok.extern.slf4j.Slf4j
@RequiredArgsConstructor
public class ProfileSearchService {

    private final ProfileSearchClient searchClient;
    private final ProfileService profileService;
    private final ProfileVisibilityService profileVisibilityService;
    private final SubscriptionService subscriptionService;
    private final ProfileBoostService profileBoostService;
    private final Clock clock;
    private final ProfileRepository profileRepository;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final com.matrimonial.api.repository.SearchActivityRepository searchActivityRepository;

    public Page<SearchResultResponse> search(String viewerUserId, SearchRequest request, Pageable pageable) {
        Profile viewer = profileService.findOwnProfileOrThrow(viewerUserId);
        if (ProfileSearchClauses.usesPremiumFilter(request) && !subscriptionService.hasPremiumSearchFilters(viewer.getId())) {
            throw new PremiumSearchFilterException();
        }
        recordPremiumSearch(viewer.getId(), request);
        Set<String> blocked = profileVisibilityService.blockedRelatedProfileIds(viewer.getId());

        ProfileSearchClient.Result result;
        try {
            result = searchClient.search(ProfileSearchClauses.of(request, viewer.getGender(), clock), pageable.getPageNumber(), pageable.getPageSize());
        } catch (DownstreamUnavailableException e) {
            throw new SearchUnavailableException();
        }

        // Only members of the viewer's own organization are found: the index lists everyone, so each hit's owner is checked.
        String viewerTenant = organizationVisibility.tenantOf(viewerUserId);
        List<ProfileSearchHit> candidates = result.hits().stream()
                .filter(hit -> !hit.profileId().equals(viewer.getId()) && !blocked.contains(hit.profileId()))
                .filter(hit -> profileRepository.findById(hit.profileId())
                        .map(p -> organizationVisibility.canSee(viewerUserId, p)).orElse(false))
                .toList();
        List<String> candidateIds = candidates.stream().map(ProfileSearchHit::profileId).toList();
        // Boosted profiles and members whose plan highlights them are listed first.
        Set<String> boosted = new java.util.HashSet<>(profileBoostService.currentlyBoostedProfileIds(candidateIds));
        boosted.addAll(subscriptionService.highlightedProfileIds(candidateIds));
        List<SearchResultResponse> results = candidates.stream()
                .sorted(Comparator.comparing(hit -> !boosted.contains(hit.profileId())))
                .map(ProfileSearchService::toResult)
                .toList();
        return new PageImpl<>(results, pageable, result.total());
    }

    /**
     * Notes that the member ran a search with a premium filter, so the plan's usage can be reported inside its dates. It is a
     * report figure only: a failure to note it must never fail the search itself.
     */
    private void recordPremiumSearch(String profileId, SearchRequest request) {
        if (!ProfileSearchClauses.usesPremiumFilter(request)) {
            return;
        }
        try {
            searchActivityRepository.save(com.matrimonial.api.domain.SearchActivity.builder()
                    .profileId(profileId).searchedAt(clock.instant()).build());
        } catch (RuntimeException e) {
            log.warn("Could not record a premium-filter search for profile {}: {}", profileId, e.toString());
        }
    }

    private static SearchResultResponse toResult(ProfileSearchHit hit) {
        return SearchResultResponse.builder()
                .profileId(hit.profileId())
                .fullName(hit.fullName())
                .gender(hit.gender() == null ? null : DomainEnums.Gender.valueOf(hit.gender()))
                .age(hit.dateOfBirth() == null ? 0 : AgeCalculator.age(hit.dateOfBirth()))
                .city(hit.city())
                .state(hit.state())
                .community(hit.community())
                .diet(hit.diet() == null ? null : DomainEnums.Diet.valueOf(hit.diet()))
                .primaryPhotoId(hit.primaryPhotoId())
                .build();
    }
}
