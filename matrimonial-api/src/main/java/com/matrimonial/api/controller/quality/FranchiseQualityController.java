package com.matrimonial.api.controller.quality;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.AgentRatingSummaryResponse;
import com.matrimonial.api.dto.ComplaintActionRequest;
import com.matrimonial.api.dto.ComplaintResponse;
import com.matrimonial.api.service.identity.CallerTenant;
import com.matrimonial.api.service.quality.AgentRatingService;
import com.matrimonial.api.service.quality.ComplaintService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * What a franchise person (or HQ) sees of service quality: how customers rate an agent, and the complaints to act on. A franchise
 * person only reaches their own franchises; HQ reaches the whole organization. Which privilege allows each call is in the gateway's catalogue.
 */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent/franchise")
@RequiredArgsConstructor
public class FranchiseQualityController {

    private final AgentRatingService ratings;
    private final ComplaintService complaints;

    @GetMapping("/agents/{agentUserId}/ratings")
    public ResponseEntity<AgentRatingSummaryResponse> ratings(Authentication authentication, @PathVariable String agentUserId) {
        return ResponseEntity.ok(ratings.summary(CallerTenant.of(authentication), agentUserId));
    }

    @GetMapping("/complaints")
    public ResponseEntity<List<ComplaintResponse>> complaints(Authentication authentication) {
        return ResponseEntity.ok(complaints.listForStaff(CallerTenant.of(authentication)));
    }

    @PutMapping("/complaints/{complaintId}")
    public ResponseEntity<ComplaintResponse> act(Authentication authentication, @PathVariable String complaintId,
                                                 @Valid @RequestBody ComplaintActionRequest request) {
        return ResponseEntity.ok(complaints.act(CallerTenant.of(authentication), authentication.getName(), complaintId, request));
    }
}
