package com.matrimonial.api.controller.profile;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.BlockedProfileResponse;
import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.dto.FavoriteProfileResponse;
import com.matrimonial.api.dto.OtherProfileResponse;
import com.matrimonial.api.dto.PreferenceRequest;
import com.matrimonial.api.dto.PreferenceResponse;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.dto.ProfileViewerResponse;
import com.matrimonial.api.dto.ReferredUserResponse;
import com.matrimonial.api.dto.UpdateProfileRequest;
import com.matrimonial.api.service.moderation.BlockService;
import com.matrimonial.api.service.profile.FavoriteService;
import com.matrimonial.api.service.profile.PreferenceService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileViewService;
import com.matrimonial.api.service.referral.ReferralService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/profiles")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;
    private final PreferenceService preferenceService;
    private final BlockService blockService;
    private final FavoriteService favoriteService;
    private final ProfileViewService profileViewService;
    private final ReferralService referralService;
    private final com.matrimonial.api.service.ratelimit.BrowseRateLimiter browseLimiter;

    @PostMapping
    public ResponseEntity<ProfileResponse> createProfile(Authentication authentication,
                                                           @Valid @RequestBody CreateProfileRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(profileService.createProfile(authentication.getName(), request));
    }

    @GetMapping("/me")
    public ResponseEntity<ProfileResponse> getOwnProfile(Authentication authentication) {
        return ResponseEntity.ok(profileService.getOwnProfile(authentication.getName()));
    }

    @PutMapping("/me")
    public ResponseEntity<ProfileResponse> updateOwnProfile(Authentication authentication,
                                                              @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(profileService.updateProfile(authentication.getName(), request));
    }

    @GetMapping("/me/preference")
    public ResponseEntity<PreferenceResponse> getOwnPreference(Authentication authentication) {
        return ResponseEntity.ok(preferenceService.getOwnPreference(authentication.getName()));
    }

    @PutMapping("/me/preference")
    public ResponseEntity<PreferenceResponse> updateOwnPreference(Authentication authentication,
                                                                    @Valid @RequestBody PreferenceRequest request) {
        return ResponseEntity.ok(preferenceService.updatePreference(authentication.getName(), request));
    }

    @GetMapping("/blocked")
    public ResponseEntity<Page<BlockedProfileResponse>> listBlocked(Authentication authentication,
                                                                       @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(blockService.listBlockedPage(authentication.getName(), pageable));
    }

    @PostMapping("/{profileId}/block")
    public ResponseEntity<Void> blockProfile(Authentication authentication, @PathVariable String profileId) {
        blockService.blockProfile(authentication.getName(), profileId);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @DeleteMapping("/{profileId}/block")
    public ResponseEntity<Void> unblockProfile(Authentication authentication, @PathVariable String profileId) {
        blockService.unblockProfile(authentication.getName(), profileId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/favorites")
    public ResponseEntity<Page<FavoriteProfileResponse>> listFavorites(Authentication authentication,
                                                                          @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(favoriteService.listFavoritesPage(authentication.getName(), pageable));
    }

    @PostMapping("/{profileId}/favorite")
    public ResponseEntity<Void> favoriteProfile(Authentication authentication, @PathVariable String profileId) {
        favoriteService.favoriteProfile(authentication.getName(), profileId);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @DeleteMapping("/{profileId}/favorite")
    public ResponseEntity<Void> unfavoriteProfile(Authentication authentication, @PathVariable String profileId) {
        favoriteService.unfavoriteProfile(authentication.getName(), profileId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/referrals")
    public ResponseEntity<Page<ReferredUserResponse>> listMyReferrals(Authentication authentication,
                                                                          @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(referralService.listMyReferralsPage(authentication.getName(), pageable));
    }

    @GetMapping("/me/viewers")
    public ResponseEntity<Page<ProfileViewerResponse>> listMyViewers(Authentication authentication,
            @PageableDefault(size = 20, sort = "viewedAt", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable pageable) {
        String profileId = profileService.findOwnProfileOrThrow(authentication.getName()).getId();
        return ResponseEntity.ok(profileViewService.listRecentViewersPage(profileId, pageable));
    }

    @GetMapping("/{profileId}")
    public ResponseEntity<OtherProfileResponse> getOtherProfile(Authentication authentication,
                                                                  @PathVariable String profileId) {
        browseLimiter.checkProfileView(authentication.getName());
        return ResponseEntity.ok(profileService.getOtherProfile(authentication.getName(), profileId));
    }
}
