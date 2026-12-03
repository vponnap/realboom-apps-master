package com.rider.customerservice.customer.controller;

import com.rider.customerservice.customer.CustomerConstants;
import com.rider.customerservice.customer.dto.CreateCustomerRequest;
import com.rider.customerservice.customer.dto.CustomerProfileResponse;
import com.rider.customerservice.customer.dto.DeleteAccountRequest;
import com.rider.customerservice.customer.dto.EmergencyContactRequest;
import com.rider.customerservice.customer.dto.FcmTokenRequest;
import com.rider.customerservice.customer.dto.PrivacyPreferencesRequest;
import com.rider.customerservice.customer.dto.ProfileImageResponse;
import com.rider.customerservice.customer.dto.SavedPlacesRequest;
import com.rider.customerservice.customer.dto.SearchHistoryItemResponse;
import com.rider.customerservice.customer.dto.SearchHistoryRequest;
import com.rider.customerservice.customer.dto.UpdateCustomerProfileRequest;
import com.rider.customerservice.customer.service.CustomerService;
import com.rider.customerservice.security.OwnershipGuard;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Customer-profile REST surface. Responses are plain DTOs/records returned directly — no
 * ResponseObject envelope (see ApiError for why) — mirroring Rider_RideService's
 * GET /rides/{rideId} style.
 */
@RestController
@RequestMapping(CustomerConstants.CUSTOMERS_PATH)
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final com.rider.customerservice.security.JwtService jwtService;

    @PostMapping
    public ResponseEntity<CustomerProfileResponse> createCustomer(@Valid @RequestBody CreateCustomerRequest request) {
        // A signed-in user may only create their own profile; backend provisioning uses the internal endpoint.
        OwnershipGuard.requireSelf(request.customerId());
        return ResponseEntity.status(HttpStatus.CREATED).body(customerService.createCustomer(request));
    }

    @GetMapping("/{customerId}")
    public ResponseEntity<CustomerProfileResponse> getProfile(
            @PathVariable String customerId,
            @org.springframework.web.bind.annotation.RequestHeader(
                    value = org.springframework.http.HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        OwnershipGuard.requireSelf(customerId);
        // The caller's own token lets a login with no profile row yet be built from their account.
        return ResponseEntity.ok(customerService.getProfile(
                customerId, authorization, jwtService.accountFromAuthorization(authorization).orElse(null)));
    }

    @PutMapping("/{customerId}")
    public ResponseEntity<CustomerProfileResponse> updateProfile(
            @PathVariable String customerId,
            @Valid @RequestBody UpdateCustomerProfileRequest request) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(customerService.updateProfile(customerId, request));
    }

    /**
     * Partial update of the four privacy-preference columns, ported from Rider_BookingsAPI's
     * {@code PUT /users/{userId}/privacy-preferences}. Only fields present (non-null) in the
     * request body are changed, matching {@link #updateProfile}'s partial-update convention.
     */
    @PutMapping("/{customerId}/privacy-preferences")
    public ResponseEntity<CustomerProfileResponse> updatePrivacyPreferences(
            @PathVariable String customerId,
            @RequestBody PrivacyPreferencesRequest request) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(customerService.updatePrivacyPreferences(customerId, request));
    }

    /**
     * Account deletion, ported from Rider_BookingsAPI's {@code DELETE /users/{userId}}.
     * Requires the caller's phone number as a confirmation check (matched against the
     * stored account's phone number) and, once confirmed and the safety guards below pass,
     * performs a hard delete of the customer row and everything this service owns for that
     * customer — see
     * {@link com.rider.customerservice.customer.service.CustomerService#deleteAccount} for
     * exactly what is and isn't cascaded, and for the active-ride / non-zero-wallet-balance
     * guards (enforced via inter-service calls, fail-closed on failure). Only the customer
     * themselves may delete their own account (enforced by {@link OwnershipGuard#requireSelf},
     * same as every other endpoint here) — this service has no admin/ops override for account
     * deletion.
     */
    @DeleteMapping("/{customerId}")
    public ResponseEntity<Void> deleteAccount(
            @PathVariable String customerId,
            @RequestBody DeleteAccountRequest request) {
        OwnershipGuard.requireSelf(customerId);
        customerService.deleteAccount(customerId, request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{customerId}/saved-places")
    public ResponseEntity<List<Map<String, String>>> getSavedPlaces(@PathVariable String customerId) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(customerService.getSavedPlaces(customerId));
    }

    @PutMapping("/{customerId}/saved-places")
    public ResponseEntity<List<Map<String, String>>> putSavedPlaces(
            @PathVariable String customerId,
            @RequestBody SavedPlacesRequest request) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(customerService.putSavedPlaces(customerId, request.places()));
    }

    @PostMapping("/{customerId}/search-history")
    public ResponseEntity<Void> addSearchHistory(
            @PathVariable String customerId,
            @RequestBody SearchHistoryRequest request) {
        OwnershipGuard.requireSelf(customerId);
        customerService.addSearchHistory(customerId, request.label());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping("/{customerId}/search-history")
    public ResponseEntity<List<SearchHistoryItemResponse>> getSearchHistory(@PathVariable String customerId) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(customerService.getSearchHistory(customerId));
    }

    @PostMapping("/{customerId}/fcm-tokens")
    public ResponseEntity<Void> addFcmToken(
            @PathVariable String customerId,
            @Valid @RequestBody FcmTokenRequest request) {
        OwnershipGuard.requireSelf(customerId);
        customerService.addFcmToken(customerId, request.token());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @DeleteMapping("/{customerId}/fcm-tokens/{token}")
    public ResponseEntity<Void> removeFcmToken(
            @PathVariable String customerId,
            @PathVariable String token) {
        OwnershipGuard.requireSelf(customerId);
        customerService.removeFcmToken(customerId, token);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{customerId}/emergency-contact")
    public ResponseEntity<CustomerProfileResponse> updateEmergencyContact(
            @PathVariable String customerId,
            @Valid @RequestBody EmergencyContactRequest request) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(customerService.updateEmergencyContact(customerId, request));
    }

    /**
     * Uploads a customer profile photo to DMS (Rider_DMS, port 9104) via CustomerService/
     * DmsServiceClient. A DMS failure is surfaced to the caller as HTTP 502 rather than
     * swallowed — see DmsIntegrationException's javadoc for why an upload failure must not
     * look like success to the mobile app that's waiting on it.
     */
    @PostMapping(value = "/{customerId}/profile-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProfileImageResponse> uploadProfileImage(
            @PathVariable String customerId,
            @RequestParam("file") MultipartFile file) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.status(HttpStatus.CREATED).body(customerService.uploadProfileImage(customerId, file));
    }

    /** Returns the stored retrieval reference for a customer's profile photo, delegating to DMS. */
    @GetMapping("/{customerId}/profile-image")
    public ResponseEntity<ProfileImageResponse> getProfileImage(@PathVariable String customerId) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(customerService.getProfileImage(customerId));
    }
}
