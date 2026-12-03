package com.rider.onboardingservice.controller;

import com.rider.onboardingservice.dto.CreateSubmissionRequest;
import com.rider.onboardingservice.dto.PatchAnswersRequest;
import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.service.OnboardingDocumentService;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import com.rider.onboardingservice.service.OnboardingSubmissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Public — not guarded by {@link com.rider.onboardingservice.security.JwtAuthFilter}. Applicants have no
 * account yet, so no identity is taken from the caller: a {@code userId} in the body
 * ({@link CreateSubmissionRequest}) is ignored.
 */
@RestController
@RequestMapping("/api/v1/onboarding/{type}")
@RequiredArgsConstructor
public class OnboardingRuntimeController {

    private final OnboardingSchemaService onboardingSchemaService;
    private final OnboardingSubmissionService onboardingSubmissionService;
    private final OnboardingDocumentService onboardingDocumentService;
    private final com.rider.onboardingservice.service.SubmissionOrganizationResolver organizationResolver;

    /** Optional (field-injected): the public sign-up rules, and the request they are checked against. Absent in plain unit tests. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.rider.onboardingservice.service.SelfRegistrationGate selfRegistration;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private jakarta.servlet.http.HttpServletRequest httpRequest;

    /** Checks a driver's chosen franchise (field-injected like the gate above, so the constructor stays as it is). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.rider.onboardingservice.service.DriverPlacementService driverPlacement;

    /** Optional (field-injected): fills catalogue-backed options (vehicle types). Absent in plain unit tests. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsService vehicleTypeOptions;

    /**
     * The published form. A field whose options come from a catalogue (the driver form's vehicle type) is served with the
     * organization's current list: the organization named by {@code organizationCode} (resolved through UAM), else the
     * signed-in caller's, else the shared one; narrowed to {@code city} when given.
     */
    @GetMapping("/active-schema")
    public ResponseEntity<ResponseObject> activeSchema(@PathVariable("type") String type,
                                                       @RequestParam(value = "organizationCode", required = false) String organizationCode,
                                                       @RequestParam(value = "city", required = false) String city) {
        String typeCode = type.toUpperCase();
        var entity = onboardingSchemaService.getActivePublishedEntity(typeCode);
        var definition = onboardingSchemaService.readDefinition(entity);
        if (vehicleTypeOptions != null) {
            String tenantId = organizationCode == null || organizationCode.isBlank()
                    ? com.rider.onboardingservice.security.TenantAccess.stamp()
                    : organizationResolver.resolveTenantId(typeCode, organizationCode);
            definition = vehicleTypeOptions.fillOptions(typeCode, definition, tenantId, city);
        }
        var response = com.rider.onboardingservice.dto.OnboardingSchemaResponse.builder()
                .id(entity.getId())
                .typeCode(entity.getTypeCode())
                .version(entity.getVersion())
                .status(entity.getStatus())
                .definition(definition)
                .publishedAt(entity.getPublishedAt())
                .createdAt(entity.getCreatedAt())
                .build();
        return ResponseEntity.ok(ResponseObject.success(response));
    }

    @PostMapping("/submissions")
    public ResponseEntity<ResponseObject> createSubmission(@PathVariable("type") String type,
                                                             @RequestBody CreateSubmissionRequest request) {
        // The applicant has no session, so a userId in the body cannot be verified and is ignored; the subject is
        // set from the account that provisioning creates on approval.
        String typeCode = type.toUpperCase();
        if (selfRegistration != null) {
            selfRegistration.beforeCreate(typeCode, clientAddress());
        }
        // The organization comes from UAM (by the public code), never from a raw id in the body.
        String tenantId = organizationResolver.resolveTenantId(typeCode, request.getOrganizationCode());
        // A chosen franchise is checked with Rider_FranchiseService (400 when not the organization's, 503 when it is down).
        String franchiseId = org.springframework.util.StringUtils.hasText(request.getFranchiseId())
                ? java.util.Objects.requireNonNull(driverPlacement, "driver placement").validatedFranchise(typeCode, tenantId, request.getFranchiseId())
                : null;
        var created = tenantId == null
                ? onboardingSubmissionService.create(typeCode, null)
                : franchiseId == null
                        ? onboardingSubmissionService.create(typeCode, null, tenantId)
                        : onboardingSubmissionService.create(typeCode, null, tenantId, franchiseId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.success(created, "Onboarding submission created."));
    }

    /**
     * Lets an applicant with no account yet (and therefore no way to log in) check their own
     * submission's status by the id the app stored locally when it was created — the only
     * tracking handle they have until/unless this reaches APPROVED and a real account exists.
     */
    @GetMapping("/submissions/{id}")
    public ResponseEntity<ResponseObject> getSubmission(@PathVariable("type") String type,
                                                         @PathVariable("id") String id) {
        var submission = onboardingSubmissionService.getOwnedSubmissionResponse(type.toUpperCase(), id);
        return ResponseEntity.ok(ResponseObject.success(submission));
    }

    @PatchMapping("/submissions/{id}")
    public ResponseEntity<ResponseObject> patchAnswers(@PathVariable("type") String type,
                                                        @PathVariable("id") String id,
                                                        @RequestBody PatchAnswersRequest request) {
        var updated = onboardingSubmissionService.patchAnswers(type.toUpperCase(), id, request.getAnswers());
        return ResponseEntity.ok(ResponseObject.success(updated));
    }

    /**
     * Uploads the file for one DOCUMENT field. The bytes go to Rider_DMS (see
     * OnboardingDocumentService); the field's answer becomes the DMS document id, which the app
     * keeps in its answers map so the next PATCH doesn't overwrite it.
     */
    @PostMapping(value = "/submissions/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseObject> uploadDocument(@PathVariable("type") String type,
                                                         @PathVariable("id") String id,
                                                         @RequestParam("fieldKey") String fieldKey,
                                                         @RequestParam("file") MultipartFile file) {
        var uploaded = onboardingDocumentService.upload(type.toUpperCase(), id, fieldKey, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.success(uploaded, "Document uploaded."));
    }

    @PostMapping("/submissions/{id}/submit")
    public ResponseEntity<ResponseObject> submit(@PathVariable("type") String type, @PathVariable("id") String id) {
        var result = onboardingSubmissionService.submit(type.toUpperCase(), id);
        return ResponseEntity.ok(ResponseObject.success(result));
    }

    /** The first address the proxies report (the client), else the connection's own. */
    private String clientAddress() {
        if (httpRequest == null) {
            return null;
        }
        String forwarded = httpRequest.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return httpRequest.getRemoteAddr();
    }
}
