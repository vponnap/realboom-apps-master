package com.matrimonial.api.controller.franchise;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.dto.franchise.ProposalSuccessStoryRequest;
import com.matrimonial.api.service.identity.CallerTenant;
import com.matrimonial.api.service.story.ProposalSuccessStoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Turns a confirmed marriage into a success story waiting for HQ's approval. Which privilege allows it is in the gateway's catalogue. */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent/franchise")
@RequiredArgsConstructor
public class ProposalSuccessStoryController {

    private final ProposalSuccessStoryService service;

    @PostMapping("/proposals/{proposalId}/success-story")
    public ResponseEntity<Map<String, String>> submit(Authentication authentication, @PathVariable String proposalId,
                                                      @Valid @RequestBody ProposalSuccessStoryRequest request) {
        SuccessStory story = service.submit(CallerTenant.of(authentication), proposalId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("storyId", story.getId(), "status", story.getStatus().name()));
    }
}
