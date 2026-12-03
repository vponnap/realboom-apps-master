package com.matrimonial.api.controller.ops.review;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.service.ops.ProfileReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/profiles")
@RequiredArgsConstructor
public class OpsProfileReviewController {

    private final ProfileReviewService profileReviewService;

    @GetMapping("/review-queue")
    public ResponseEntity<Page<ProfileResponse>> reviewQueue(@RequestParam(required = false) DomainEnums.ReviewStatus status,
                                                               @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(profileReviewService.reviewQueue(status, pageable));
    }

    @GetMapping("/search")
    public ResponseEntity<Page<ProfileResponse>> searchByName(@RequestParam String name,
                                                                 @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(profileReviewService.searchByName(name, pageable));
    }

    @GetMapping("/{profileId}")
    public ResponseEntity<ProfileResponse> getProfile(@PathVariable String profileId) {
        return ResponseEntity.ok(profileReviewService.getProfile(profileId));
    }

    @PostMapping("/{profileId}/approve")
    public ResponseEntity<ProfileResponse> approve(Authentication authentication, @PathVariable String profileId,
                                                     @Valid @RequestBody(required = false) ReviewDecisionRequest request) {
        return ResponseEntity.ok(profileReviewService.approve(authentication.getName(), profileId,
                request != null ? request : new ReviewDecisionRequest()));
    }

    @PostMapping("/{profileId}/reject")
    public ResponseEntity<ProfileResponse> reject(Authentication authentication, @PathVariable String profileId,
                                                    @Valid @RequestBody ReviewDecisionRequest request) {
        return ResponseEntity.ok(profileReviewService.reject(authentication.getName(), profileId, request));
    }
}
