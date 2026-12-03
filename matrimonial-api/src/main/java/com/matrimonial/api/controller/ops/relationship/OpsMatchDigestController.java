package com.matrimonial.api.controller.ops.relationship;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.MatchDigestSummaryResponse;
import com.matrimonial.api.service.matchmaking.MatchDigestService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/matchmaking")
@RequiredArgsConstructor
public class OpsMatchDigestController {

    private final MatchDigestService matchDigestService;

    @PostMapping("/digests/send")
    public ResponseEntity<MatchDigestSummaryResponse> sendDigests() {
        return ResponseEntity.ok(matchDigestService.sendDigests());
    }
}
