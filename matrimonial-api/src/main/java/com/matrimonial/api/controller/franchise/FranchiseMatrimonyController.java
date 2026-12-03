package com.matrimonial.api.controller.franchise;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.dto.franchise.CustomerLookupResponse;
import com.matrimonial.api.dto.franchise.FranchiseBiodataRequest;
import com.matrimonial.api.dto.franchise.FranchiseBiodataResponse;
import com.matrimonial.api.dto.franchise.FranchiseConsentRequest;
import com.matrimonial.api.dto.franchise.FranchiseProposalConfirmRequest;
import com.matrimonial.api.dto.franchise.FranchiseProposalCreateRequest;
import com.matrimonial.api.dto.franchise.FranchiseProposalDetailResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalStepRequest;
import com.matrimonial.api.exception.InvalidProposalException;
import com.matrimonial.api.service.franchise.CustomerLookupService;
import com.matrimonial.api.service.franchise.FranchiseBiodataService;
import com.matrimonial.api.service.franchise.FranchiseProposalService;
import com.matrimonial.api.service.identity.CallerTenant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The agent's side of the franchise (broker-led) matrimony flow: biodata and consent of a customer, and the proposals between
 * two customers. Which privileges allow each call is in the gateway's catalogue; the organization comes from the token, and the
 * caller's franchises limit which customers and proposals are reachable.
 */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent/franchise")
@RequiredArgsConstructor
public class FranchiseMatrimonyController {

    private final FranchiseBiodataService biodataService;
    private final FranchiseProposalService proposalService;
    private final CustomerLookupService customerLookup;

    @GetMapping("/biodata/{profileId}")
    public ResponseEntity<FranchiseBiodataResponse> biodata(Authentication authentication, @PathVariable String profileId) {
        return ResponseEntity.ok(biodataService.get(tenant(authentication), profileId));
    }

    @PutMapping("/biodata/{profileId}")
    public ResponseEntity<FranchiseBiodataResponse> saveBiodata(Authentication authentication, @PathVariable String profileId,
                                                                @Valid @RequestBody FranchiseBiodataRequest request) {
        return ResponseEntity.ok(biodataService.save(tenant(authentication), profileId, request));
    }

    @PostMapping("/biodata/{profileId}/consent")
    public ResponseEntity<FranchiseBiodataResponse> consent(Authentication authentication, @PathVariable String profileId,
                                                            @Valid @RequestBody FranchiseConsentRequest request) {
        return ResponseEntity.ok(biodataService.recordConsent(authentication.getName(), tenant(authentication), profileId, request));
    }

    /** Customers of the organization by name, whatever franchise: the other side of a proposal may be another franchise's customer. */
    @GetMapping("/customers/lookup")
    public ResponseEntity<Page<CustomerLookupResponse>> lookup(Authentication authentication, @RequestParam String query,
                                                               @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(customerLookup.search(tenant(authentication), query, pageable));
    }

    @PostMapping("/proposals")
    public ResponseEntity<FranchiseProposalDetailResponse> create(Authentication authentication,
                                                                  @Valid @RequestBody FranchiseProposalCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(proposalService.create(authentication.getName(), tenant(authentication), request));
    }

    @GetMapping("/proposals")
    public ResponseEntity<Page<FranchiseProposalResponse>> list(Authentication authentication,
                                                                @RequestParam(required = false) String profileId,
                                                                @RequestParam(required = false) ProposalStage stage,
                                                                @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(proposalService.list(tenant(authentication), profileId, stage, pageable));
    }

    @GetMapping("/proposals/{proposalId}")
    public ResponseEntity<FranchiseProposalDetailResponse> proposal(Authentication authentication, @PathVariable String proposalId) {
        return ResponseEntity.ok(proposalService.get(tenant(authentication), proposalId));
    }

    @PostMapping("/proposals/{proposalId}/steps")
    public ResponseEntity<FranchiseProposalDetailResponse> step(Authentication authentication, @PathVariable String proposalId,
                                                                @Valid @RequestBody FranchiseProposalStepRequest request) {
        return ResponseEntity.ok(proposalService.recordStep(authentication.getName(), tenant(authentication), proposalId, request));
    }

    @PostMapping("/proposals/{proposalId}/confirmations")
    public ResponseEntity<FranchiseProposalDetailResponse> confirm(Authentication authentication, @PathVariable String proposalId,
                                                                   @Valid @RequestBody FranchiseProposalConfirmRequest request) {
        return ResponseEntity.ok(proposalService.confirm(authentication.getName(), tenant(authentication), proposalId, request));
    }

    /** The organization of the session; the franchise flow never works without one. */
    private static String tenant(Authentication authentication) {
        String tenantId = CallerTenant.of(authentication);
        if (tenantId == null) {
            throw new InvalidProposalException("The session has no organization");
        }
        return tenantId;
    }
}
