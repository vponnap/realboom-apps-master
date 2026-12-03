package com.matrimonial.api.controller.match;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.MatchResponse;
import com.matrimonial.api.service.matching.MatchingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Suggested matches for the caller, and "not interested". */
@RestController
@RequestMapping(ApiPaths.BASE + "/profiles")
@RequiredArgsConstructor
public class MatchController {

    private final MatchingService matchingService;

    @GetMapping("/matches")
    public ResponseEntity<List<MatchResponse>> getMatches(Authentication authentication) {
        return ResponseEntity.ok(matchingService.getMatches(authentication.getName()));
    }

    /**
     * "Not interested" - drops this profile out of the caller's suggestions for good. A sub-resource of /matches because that
     * is what it acts on: the caller's suggestion list, not the other profile. 204 and idempotent.
     */
    @PostMapping("/matches/{profileId}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismissSuggestion(Authentication authentication, @PathVariable String profileId) {
        matchingService.dismissSuggestion(authentication.getName(), profileId);
    }

    /** Undo the above - what an "Undo" on the client calls. Also 204 and idempotent. */
    @DeleteMapping("/matches/{profileId}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restoreSuggestion(Authentication authentication, @PathVariable String profileId) {
        matchingService.restoreSuggestion(authentication.getName(), profileId);
    }
}
