package com.matrimonial.api.controller.internal;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.InternalCreateProfileRequest;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.service.profile.ProfileProvisioningService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service only: reachable with the shared {@code X-Rider-Service-Token} (see
 * InternalServiceSecurityConfig), never with an end-user token.
 */
@RestController
@RequestMapping(ApiPaths.INTERNAL_BASE + "/profiles")
@RequiredArgsConstructor
public class InternalProfileController {

    private final ProfileProvisioningService profileProvisioningService;

    /**
     * Creates the profile for an approved applicant. Answers 409 PROFILE_ALREADY_EXISTS when the user already has
     * one, so the caller can safely retry.
     */
    @PostMapping
    public ResponseEntity<ProfileResponse> create(@Valid @RequestBody InternalCreateProfileRequest request) {
        ProfileResponse created = profileProvisioningService.provision(
                request.getUserId(), request.getProfile(), request.getReferralCode(), request.getPhotoDocumentIds(), request.getFranchiseCode());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
