package com.matrimonial.api.controller.quality;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.RateAgentRequest;
import com.matrimonial.api.service.identity.CallerTenant;
import com.matrimonial.api.service.quality.AgentRatingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** A customer rates the agent who manages them. Which privilege allows it is in the gateway's catalogue. */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent-ratings")
@RequiredArgsConstructor
public class AgentRatingController {

    private final AgentRatingService service;

    @PostMapping
    public ResponseEntity<Map<String, String>> rate(Authentication authentication, @Valid @RequestBody RateAgentRequest request) {
        var rating = service.rate(CallerTenant.of(authentication), authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("ratingId", rating.getId()));
    }
}
