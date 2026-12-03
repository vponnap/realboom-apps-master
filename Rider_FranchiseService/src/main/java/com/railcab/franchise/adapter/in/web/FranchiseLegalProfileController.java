package com.railcab.franchise.adapter.in.web;

import java.time.Instant;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.FranchiseLegalProfileUseCase;
import com.railcab.franchise.common.CommonConstants;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.common.FieldValidationError;
import com.railcab.franchise.domain.legal.LegalProfileValidationException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * A franchise's legal profile (legal entity, tax ids, addresses). Administrators reach any franchise of the organization; an owner
 * reaches only their own under {@code /mine}. The organization and the caller always come from the token. A franchise the caller
 * may not reach is a 404; one without a saved profile answers an empty profile.
 */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise legal profile", description = "A franchise's legal entity, tax ids and registered and operating addresses.")
public class FranchiseLegalProfileController {

    private final FranchiseLegalProfileUseCase useCase;
    private final CommonRequestMapper requestMapper;

    public FranchiseLegalProfileController(FranchiseLegalProfileUseCase useCase, CommonRequestMapper requestMapper) {
        this.useCase = useCase;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "Get a franchise's legal profile", description = "Administrator. Any franchise of the organization; an empty profile (version null) when none is saved yet. 404 when the organization has no such franchise.")
    @GetMapping("/{franchiseId}/legal-profile")
    public CommonResponseObject get(@PathVariable String franchiseId) {
        return CommonResponseObject.success(LegalProfileResponse.of(useCase.get(CallerContext.tenant(), franchiseId)));
    }

    @Operation(summary = "Save a franchise's legal profile", description = "Administrator. Replaces the whole profile; version is the one read (null for the first save), 409 legalProfile.staleVersion when it is not the stored one. 400 with a legalProfile.* message key and the field when a rule is broken. Payload is a LegalProfileRequest.")
    @PutMapping("/{franchiseId}/legal-profile")
    public CommonResponseObject update(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        LegalProfileRequest request = requestMapper.requireRequestObject(body, LegalProfileRequest.class);
        return CommonResponseObject.success(LegalProfileResponse.of(
                useCase.update(CallerContext.tenant(), CallerContext.userId(), franchiseId, request.toDraft())));
    }

    @Operation(summary = "Get my franchise's legal profile", description = "Owner. Only a franchise the signed-in person owns (404 otherwise); an empty profile when none is saved yet.")
    @GetMapping("/mine/{franchiseId}/legal-profile")
    public CommonResponseObject getMine(@PathVariable String franchiseId) {
        return CommonResponseObject.success(LegalProfileResponse.of(useCase.getMine(CallerContext.tenant(), CallerContext.userId(), franchiseId)));
    }

    @Operation(summary = "Save my franchise's legal profile", description = "Owner. Only a franchise the signed-in person owns (404 otherwise); the same rules as the administrator's save. Payload is a LegalProfileRequest.")
    @PutMapping("/mine/{franchiseId}/legal-profile")
    public CommonResponseObject updateMine(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        LegalProfileRequest request = requestMapper.requireRequestObject(body, LegalProfileRequest.class);
        return CommonResponseObject.success(LegalProfileResponse.of(
                useCase.updateMine(CallerContext.tenant(), CallerContext.userId(), franchiseId, request.toDraft())));
    }

    /** A broken rule: 400 whose message is the translatable key, with the field at fault in the field-error list. */
    @ExceptionHandler(LegalProfileValidationException.class)
    public ResponseEntity<CommonResponseObject> handleInvalid(LegalProfileValidationException ex) {
        return ResponseEntity.badRequest().body(new CommonResponseObject(false, ex.messageKey(),
                List.of(new FieldValidationError(ex.field(), ex.messageKey())), CommonConstants.VALIDATION_ERROR_CODE, Instant.now()));
    }
}
