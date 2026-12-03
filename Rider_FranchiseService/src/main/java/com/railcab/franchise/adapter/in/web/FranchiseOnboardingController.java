package com.railcab.franchise.adapter.in.web;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.OnboardingRequests.AgreementRequest;
import com.railcab.franchise.adapter.in.web.OnboardingRequests.BankAccountRequest;
import com.railcab.franchise.adapter.in.web.OnboardingRequests.KycDocumentRequest;
import com.railcab.franchise.adapter.in.web.OnboardingRequests.ReviewRequest;
import com.railcab.franchise.application.FranchiseOnboardingUseCase;
import com.railcab.franchise.common.CommonConstants;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.common.FieldValidationError;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.onboarding.OnboardingIncompleteException;
import com.railcab.franchise.domain.onboarding.OnboardingValidationException;
import com.railcab.franchise.domain.onboarding.OnboardingView;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * A franchise's onboarding: KYC documents, the payout bank account, the agreement and activation. Administrators reach any franchise
 * of the organization; an owner reaches only their own under {@code /mine/{franchiseId}} and gets the owner's shape (bank account
 * number and IBAN masked). The organization and the caller always come from the token. Every endpoint answers the whole onboarding
 * read model.
 */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise onboarding", description = "KYC documents, payout bank account, agreement and activation of a franchise.")
public class FranchiseOnboardingController {

    private final FranchiseOnboardingUseCase useCase;
    private final CommonRequestMapper requestMapper;

    public FranchiseOnboardingController(FranchiseOnboardingUseCase useCase, CommonRequestMapper requestMapper) {
        this.useCase = useCase;
        this.requestMapper = requestMapper;
    }

    // ---- owner ----------------------------------------------------------------------------------------------------------

    @Operation(summary = "Get my franchise's onboarding", description = "Owner. Only a franchise the signed-in person owns (404 otherwise). The bank account number and IBAN are masked.")
    @GetMapping("/mine/{franchiseId}/onboarding")
    public CommonResponseObject getMine(@PathVariable String franchiseId) {
        return ok(useCase.getMine(CallerContext.tenant(), CallerContext.userId(), franchiseId));
    }

    @Operation(summary = "Add a KYC document to my franchise", description = "Owner. The file is uploaded to the document service first; this records it as SUBMITTED. At most 20 documents. 400 with a franchiseOnboarding.* key and the field when a rule is broken. Payload is a KycDocumentRequest.")
    @PostMapping("/mine/{franchiseId}/kyc-documents")
    public ResponseEntity<CommonResponseObject> submitDocumentMine(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        String tenant = CallerContext.tenant();
        KycDocumentRequest request = requestMapper.requireRequestObject(body, KycDocumentRequest.class);
        return created(useCase.submitDocumentMine(tenant, CallerContext.userId(), franchiseId, request.toDraft()));
    }

    @Operation(summary = "Withdraw a KYC document of my franchise", description = "Owner. A VERIFIED document cannot be withdrawn (409 franchiseOnboarding.documentVerified); a document of another franchise is a 404.")
    @DeleteMapping("/mine/{franchiseId}/kyc-documents/{documentId}")
    public CommonResponseObject withdrawDocumentMine(@PathVariable String franchiseId, @PathVariable String documentId) {
        return ok(useCase.withdrawDocumentMine(CallerContext.tenant(), CallerContext.userId(), franchiseId, documentId));
    }

    @Operation(summary = "Save my franchise's payout bank account", description = "Owner. Any save makes it SUBMITTED again. version is the one read (null for the first save), 409 franchiseOnboarding.staleVersion otherwise. Payload is a BankAccountRequest.")
    @PutMapping("/mine/{franchiseId}/bank-account")
    public CommonResponseObject saveBankAccountMine(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        String tenant = CallerContext.tenant();
        BankAccountRequest request = requestMapper.requireRequestObject(body, BankAccountRequest.class);
        return ok(useCase.saveBankAccountMine(tenant, CallerContext.userId(), franchiseId, request.toDraft()));
    }

    // ---- administrator --------------------------------------------------------------------------------------------------

    @Operation(summary = "Get a franchise's onboarding", description = "Administrator. Any franchise of the organization (404 otherwise), with the full bank account.")
    @GetMapping("/{franchiseId}/onboarding")
    public CommonResponseObject get(@PathVariable String franchiseId) {
        return ok(useCase.get(CallerContext.tenant(), franchiseId));
    }

    @Operation(summary = "Add a KYC document to a franchise", description = "Administrator. The same rules as the owner's. Payload is a KycDocumentRequest.")
    @PostMapping("/{franchiseId}/kyc-documents")
    public ResponseEntity<CommonResponseObject> submitDocument(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        String tenant = CallerContext.tenant();
        KycDocumentRequest request = requestMapper.requireRequestObject(body, KycDocumentRequest.class);
        return created(useCase.submitDocument(tenant, CallerContext.userId(), franchiseId, request.toDraft()));
    }

    @Operation(summary = "Verify or reject a KYC document", description = "Administrator. decision VERIFY or REJECT; a reason is required to reject. Payload is a ReviewRequest.")
    @PutMapping("/{franchiseId}/kyc-documents/{documentId}/review")
    public CommonResponseObject reviewDocument(@PathVariable String franchiseId, @PathVariable String documentId,
                                               @Valid @RequestBody CommonRequestObject body) {
        String tenant = CallerContext.tenant();
        ReviewRequest request = requestMapper.requireRequestObject(body, ReviewRequest.class);
        return ok(useCase.reviewDocument(tenant, CallerContext.userId(), franchiseId, documentId, request.decision(), request.reason()));
    }

    @Operation(summary = "Save a franchise's payout bank account", description = "Administrator. The same rules as the owner's. Payload is a BankAccountRequest.")
    @PutMapping("/{franchiseId}/bank-account")
    public CommonResponseObject saveBankAccount(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        String tenant = CallerContext.tenant();
        BankAccountRequest request = requestMapper.requireRequestObject(body, BankAccountRequest.class);
        return ok(useCase.saveBankAccount(tenant, CallerContext.userId(), franchiseId, request.toDraft()));
    }

    @Operation(summary = "Verify or reject a franchise's bank account", description = "Administrator. 409 franchiseOnboarding.noBankAccount when none is saved. Payload is a ReviewRequest.")
    @PutMapping("/{franchiseId}/bank-account/review")
    public CommonResponseObject reviewBankAccount(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        String tenant = CallerContext.tenant();
        ReviewRequest request = requestMapper.requireRequestObject(body, ReviewRequest.class);
        return ok(useCase.reviewBankAccount(tenant, CallerContext.userId(), franchiseId, request.decision(), request.reason()));
    }

    @Operation(summary = "Record a franchise's agreement", description = "Administrator. Recording again replaces it; version is the one read (null for the first), 409 franchiseOnboarding.staleVersion otherwise. Payload is an AgreementRequest.")
    @PutMapping("/{franchiseId}/agreement")
    public CommonResponseObject recordAgreement(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        String tenant = CallerContext.tenant();
        AgreementRequest request = requestMapper.requireRequestObject(body, AgreementRequest.class);
        return ok(useCase.recordAgreement(tenant, CallerContext.userId(), franchiseId, request.toDraft()));
    }

    @Operation(summary = "Activate a franchise", description = "Administrator. Body {} (ignored). 409 franchiseOnboarding.alreadyActive when it is already ONBOARDED; 409 franchiseOnboarding.incomplete with the missing checklist keys as responseObject when the checklist is not complete. An activated franchise can add agents.")
    @PutMapping("/{franchiseId}/activation")
    public CommonResponseObject activate(@PathVariable String franchiseId) {
        return ok(useCase.activate(CallerContext.tenant(), CallerContext.userId(), franchiseId));
    }

    // ---- errors ---------------------------------------------------------------------------------------------------------

    /** A broken rule: 400 whose message is the translatable key, with the field at fault in the field-error list. */
    @ExceptionHandler(OnboardingValidationException.class)
    public ResponseEntity<CommonResponseObject> handleInvalid(OnboardingValidationException ex) {
        return ResponseEntity.badRequest().body(new CommonResponseObject(false, ex.messageKey(),
                List.of(new FieldValidationError(ex.field(), ex.messageKey())), CommonConstants.VALIDATION_ERROR_CODE, Instant.now()));
    }

    /** Activation of an incomplete franchise: 409 with the checklist keys still missing as the response object. */
    @ExceptionHandler(OnboardingIncompleteException.class)
    public ResponseEntity<CommonResponseObject> handleIncomplete(OnboardingIncompleteException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CommonResponseObject(false, ex.getMessage(), ex.missing(),
                FranchiseException.Kind.CONFLICT.name(), Instant.now()));
    }

    private static CommonResponseObject ok(OnboardingView view) {
        return CommonResponseObject.success(OnboardingResponse.of(view));
    }

    private static ResponseEntity<CommonResponseObject> created(OnboardingView view) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ok(view));
    }
}
