package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.OnboardingTypeRequest;
import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.service.OnboardingTypeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Guarded by {@link com.rider.onboardingservice.security.AdminJwtAuthFilter} via the /admin prefix. */
@RestController
@RequestMapping("/api/v1/onboarding/admin/onboarding-types")
@RequiredArgsConstructor
public class AdminOnboardingTypeController {

    private final OnboardingTypeService onboardingTypeService;

    @GetMapping
    public ResponseEntity<ResponseObject> list() {
        return ResponseEntity.ok(ResponseObject.success(onboardingTypeService.listAll()));
    }

    @PostMapping
    public ResponseEntity<ResponseObject> create(@Valid @RequestBody OnboardingTypeRequest request) {
        var created = onboardingTypeService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.success(created, "Onboarding type created."));
    }

    /** Which workflow process reviews this type; a blank value resets it to generic-review. */
    @PatchMapping("/{code}/workflow-process")
    public ResponseEntity<ResponseObject> setWorkflowProcess(@PathVariable String code, @RequestParam(required = false) String processKey) {
        var updated = onboardingTypeService.setWorkflowProcessKey(code, processKey);
        return ResponseEntity.ok(ResponseObject.success(updated, "Onboarding type updated."));
    }

    @PatchMapping("/{code}/requires-review")
    public ResponseEntity<ResponseObject> setRequiresReview(@PathVariable String code, @RequestParam boolean value) {
        var updated = onboardingTypeService.setRequiresReview(code, value);
        return ResponseEntity.ok(ResponseObject.success(updated, "Onboarding type updated."));
    }
}
