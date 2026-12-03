package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.config.DefaultOnboardingDefinitions;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Guarded by {@link com.rider.onboardingservice.security.AdminJwtAuthFilter} via the /admin prefix. */
@RestController
@RequestMapping("/api/v1/onboarding/admin/onboarding-types/{type}/schemas")
@RequiredArgsConstructor
public class AdminOnboardingSchemaController {

    private final OnboardingSchemaService onboardingSchemaService;

    @GetMapping
    public ResponseEntity<ResponseObject> listVersions(@PathVariable("type") String type) {
        return ResponseEntity.ok(ResponseObject.success(onboardingSchemaService.listVersions(type.toUpperCase())));
    }

    /**
     * The built-in step/field definition {@link com.rider.onboardingservice.config.DefaultOnboardingSeeder}
     * seeds for this type on first boot -- only ever applied once, so a type's already-published
     * schema can drift from this if the definition is later changed in code. AdminWeb's "Load
     * Defaults" builder action calls this to let an admin pull the current default back in as a
     * new draft and republish it, rather than hand-rebuilding every step/field in the UI.
     */
    @GetMapping("/defaults")
    public ResponseEntity<ResponseObject> defaultDefinition(@PathVariable("type") String type) {
        var supplier = DefaultOnboardingDefinitions.BY_CODE.get(type.toUpperCase());
        if (supplier == null) {
            throw new NotFoundException("No built-in default schema exists for type '" + type.toUpperCase() + "'.");
        }
        return ResponseEntity.ok(ResponseObject.success(supplier.get()));
    }

    @PostMapping
    public ResponseEntity<ResponseObject> createDraft(@PathVariable("type") String type,
                                                       @RequestBody OnboardingSchemaDefinition definition) {
        var created = onboardingSchemaService.createDraft(type.toUpperCase(), definition);
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.success(created, "Draft schema version created."));
    }

    @PutMapping("/{version}")
    public ResponseEntity<ResponseObject> updateDraft(@PathVariable("type") String type,
                                                       @PathVariable("version") int version,
                                                       @RequestBody OnboardingSchemaDefinition definition) {
        var updated = onboardingSchemaService.updateDraft(type.toUpperCase(), version, definition);
        return ResponseEntity.ok(ResponseObject.success(updated, "Draft schema version updated."));
    }

    @PostMapping("/{version}/publish")
    public ResponseEntity<ResponseObject> publish(@PathVariable("type") String type,
                                                   @PathVariable("version") int version) {
        var published = onboardingSchemaService.publish(type.toUpperCase(), version);
        return ResponseEntity.ok(ResponseObject.success(published, "Schema version published."));
    }

    /** Rolls back to a previously-published (now ARCHIVED) version -- see
     *  OnboardingSchemaService#republish for why this never affects an in-flight or already
     *  completed submission pinned to whichever version was active when it was created. */
    @PostMapping("/{version}/republish")
    public ResponseEntity<ResponseObject> republish(@PathVariable("type") String type,
                                                     @PathVariable("version") int version) {
        var republished = onboardingSchemaService.republish(type.toUpperCase(), version);
        return ResponseEntity.ok(ResponseObject.success(republished, "Schema version re-published."));
    }
}
