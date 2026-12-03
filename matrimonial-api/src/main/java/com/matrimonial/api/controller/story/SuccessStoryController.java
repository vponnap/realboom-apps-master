package com.matrimonial.api.controller.story;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.SubmitSuccessStoryRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.service.story.SuccessStoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/success-stories")
@RequiredArgsConstructor
public class SuccessStoryController {

    private final SuccessStoryService successStoryService;

    @PostMapping
    public ResponseEntity<SuccessStoryResponse> submit(Authentication authentication,
                                                         @Valid @RequestBody SubmitSuccessStoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(successStoryService.submitStory(authentication.getName(), request));
    }

    @GetMapping
    public ResponseEntity<Page<SuccessStoryResponse>> listApproved(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(successStoryService.listApprovedStories(pageable));
    }

    /** Always newest-first regardless of any sort in pageable - see SuccessStoryService.listMySubmittedStories, an in-memory pagination over a small, fixed-order list. */
    @GetMapping("/mine")
    public ResponseEntity<Page<SuccessStoryResponse>> listMine(Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(successStoryService.listMySubmittedStories(authentication.getName(), pageable));
    }
}
