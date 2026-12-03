package com.matrimonial.api.controller.interest;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.MutualMatchResponse;
import com.matrimonial.api.service.interest.MutualMatchService;
import com.matrimonial.api.service.profile.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/matches")
@RequiredArgsConstructor
public class MutualMatchController {

    private final MutualMatchService mutualMatchService;
    private final ProfileService profileService;

    @GetMapping
    public ResponseEntity<Page<MutualMatchResponse>> listMatches(Authentication authentication,
                                                                    @PageableDefault(size = 20) Pageable pageable) {
        String profileId = profileService.findOwnProfileOrThrow(authentication.getName()).getId();
        return ResponseEntity.ok(mutualMatchService.listMatchesPage(profileId, pageable));
    }

    @PostMapping("/{matchId}/unmatch")
    public ResponseEntity<MutualMatchResponse> unmatch(Authentication authentication, @PathVariable String matchId) {
        String profileId = profileService.findOwnProfileOrThrow(authentication.getName()).getId();
        return ResponseEntity.ok(mutualMatchService.unmatch(profileId, matchId));
    }
}
