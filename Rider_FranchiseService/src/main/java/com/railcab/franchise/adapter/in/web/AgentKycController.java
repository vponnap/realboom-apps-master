package com.railcab.franchise.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.OnboardingRequests.KycDocumentRequest;
import com.railcab.franchise.adapter.in.web.OnboardingRequests.ReviewRequest;
import com.railcab.franchise.application.AgentKycService;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** KYC of agents: read, add and (administrators only) review documents. The owner's calls are under {@code /mine}. */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Agent KYC", description = "Identity and address documents of a franchise's agents, with their review.")
public class AgentKycController {

    private final AgentKycService kyc;
    private final CommonRequestMapper requestMapper;

    public AgentKycController(AgentKycService kyc, CommonRequestMapper requestMapper) {
        this.kyc = kyc;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "An agent's KYC", description = "Administrator. The agent's documents (numbers masked) and their status: VERIFIED once an identity proof is verified, PENDING, or NONE.")
    @GetMapping("/{franchiseId}/agents/{memberId}/kyc")
    public CommonResponseObject get(@PathVariable String franchiseId, @PathVariable String memberId) {
        return CommonResponseObject.success(kyc.view(CallerContext.tenant(), CallerContext.userId(), franchiseId, memberId, false));
    }

    @Operation(summary = "Add a KYC document for an agent", description = "Administrator. The file is uploaded to the document service first; this records it as SUBMITTED. At most 10 per agent. Payload is a KycDocumentRequest.")
    @PostMapping("/{franchiseId}/agents/{memberId}/kyc-documents")
    public ResponseEntity<CommonResponseObject> add(@PathVariable String franchiseId, @PathVariable String memberId,
                                                    @Valid @RequestBody CommonRequestObject body) {
        KycDocumentRequest request = requestMapper.requireRequestObject(body, KycDocumentRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(
                kyc.submit(CallerContext.tenant(), CallerContext.userId(), franchiseId, memberId, request.toDraft(), false)));
    }

    @Operation(summary = "Verify or reject an agent's KYC document", description = "Administrator. decision VERIFY or REJECT; a reason is required to reject. Payload is a ReviewRequest.")
    @PutMapping("/{franchiseId}/agents/{memberId}/kyc-documents/{documentId}/review")
    public CommonResponseObject review(@PathVariable String franchiseId, @PathVariable String memberId, @PathVariable String documentId,
                                       @Valid @RequestBody CommonRequestObject body) {
        ReviewRequest request = requestMapper.requireRequestObject(body, ReviewRequest.class);
        return CommonResponseObject.success(kyc.review(CallerContext.tenant(), CallerContext.userId(), franchiseId, memberId, documentId,
                request.decision(), request.reason()));
    }

    @Operation(summary = "My agent's KYC", description = "Owner. The KYC of an agent of a franchise the signed-in person owns (404 for any other franchise).")
    @GetMapping("/mine/{franchiseId}/agents/{memberId}/kyc")
    public CommonResponseObject getMine(@PathVariable String franchiseId, @PathVariable String memberId) {
        return CommonResponseObject.success(kyc.view(CallerContext.tenant(), CallerContext.userId(), franchiseId, memberId, true));
    }

    @Operation(summary = "Add a KYC document for my agent", description = "Owner. The same rules as the administrator's; only an administrator can verify it. Payload is a KycDocumentRequest.")
    @PostMapping("/mine/{franchiseId}/agents/{memberId}/kyc-documents")
    public ResponseEntity<CommonResponseObject> addMine(@PathVariable String franchiseId, @PathVariable String memberId,
                                                        @Valid @RequestBody CommonRequestObject body) {
        KycDocumentRequest request = requestMapper.requireRequestObject(body, KycDocumentRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(
                kyc.submit(CallerContext.tenant(), CallerContext.userId(), franchiseId, memberId, request.toDraft(), true)));
    }
}
