package com.matrimonial.api.controller.ops.review;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.service.ops.SuccessStoryReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
@RequestMapping(ApiPaths.BASE + "/ops/success-stories")
@RequiredArgsConstructor
public class OpsSuccessStoryController {

    private final SuccessStoryReviewService successStoryReviewService;

    @GetMapping("/review-queue")
    public ResponseEntity<Page<SuccessStoryResponse>> reviewQueue(@RequestParam(required = false) DomainEnums.ReviewStatus status,
                                                                    @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(successStoryReviewService.reviewQueue(status, pageable));
    }

    @PostMapping("/{storyId}/approve")
    public ResponseEntity<SuccessStoryResponse> approve(Authentication authentication, @PathVariable String storyId,
                                                          @RequestBody(required = false) ReviewDecisionRequest request) {
        return ResponseEntity.ok(successStoryReviewService.approve(authentication.getName(), storyId,
                request != null ? request : new ReviewDecisionRequest()));
    }

    @PostMapping("/{storyId}/reject")
    public ResponseEntity<SuccessStoryResponse> reject(Authentication authentication, @PathVariable String storyId,
                                                         @Valid @RequestBody ReviewDecisionRequest request) {
        return ResponseEntity.ok(successStoryReviewService.reject(authentication.getName(), storyId, request));
    }
}
