package com.railcab.franchise.adapter.in.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.DemandVoteUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Service-to-service: a deleted account is detached from its demand votes. Reachable with the shared
 * {@code X-Rider-Service-Token} only, not in the gateway's catalogue. It is about a person, not an organization: a deleted
 * account leaves every organization at once, so its votes are detached everywhere (the votes keep counting, anonymously).
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE + "/demand-votes")
@Tag(name = "Demand votes (internal)", description = "Detaching a deleted account from its demand votes.")
public class InternalDemandVoteController {

    private final DemandVoteUseCase demand;
    private final CommonRequestMapper requestMapper;

    public InternalDemandVoteController(DemandVoteUseCase demand, CommonRequestMapper requestMapper) {
        this.demand = demand;
        this.requestMapper = requestMapper;
    }

    /** The account whose votes are detached (its UAM user id). */
    public record ErasureRequest(@NotBlank @Size(max = 100) String userId) {
    }

    /** How many votes were detached (0 when there were none, or on a repeat). */
    public record ErasureResult(int erased) {
    }

    @Operation(summary = "Detach a deleted account from its demand votes",
            description = "Replaces the person on each of their votes, in every organization, by an anonymous id: the counts stay, the person "
                    + "is gone. Safe to repeat. Payload is an ErasureRequest.")
    @PostMapping("/erasures")
    public ResponseEntity<CommonResponseObject> erase(@Valid @RequestBody CommonRequestObject body) {
        ErasureRequest request = requestMapper.requireRequestObject(body, ErasureRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(new ErasureResult(demand.eraseVoter(request.userId()))));
    }
}
