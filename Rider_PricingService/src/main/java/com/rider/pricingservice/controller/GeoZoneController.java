package com.rider.pricingservice.controller;

import com.rider.pricingservice.dto.GeoZoneRequest;
import com.rider.pricingservice.dto.GeoZoneResponse;
import com.rider.pricingservice.dto.ResponseObject;
import com.rider.pricingservice.security.AuthPrincipal;
import com.rider.pricingservice.security.TenantConstants;
import com.rider.pricingservice.service.GeoZoneService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * Geo zones drawn in the admin console's Fare Engine: a polygon on the map with its own fare
 * overrides. Reached through the gateway as {@code /api/v1/rider/pricing/pricing/geo-zones}.
 *
 * <p>Like the fare-config admin endpoints this needs a valid bearer token, and additionally
 * rejects the two end-user personas (CUSTOMER, DRIVER): zones are staff-only configuration.
 */
@RestController
@RequestMapping("/api/v1/pricing/geo-zones")
@RequiredArgsConstructor
public class GeoZoneController {

    private final GeoZoneService geoZoneService;

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller) {
        return guarded(caller, () -> geoZoneService.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> get(@RequestAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                              @PathVariable String id) {
        return guarded(caller, () -> geoZoneService.get(id));
    }

    @PostMapping
    public ResponseEntity<ResponseObject> create(@RequestAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                 @RequestBody GeoZoneRequest request) {
        return guarded(caller, () -> geoZoneService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ResponseObject> update(@RequestAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                 @PathVariable String id,
                                                 @RequestBody GeoZoneRequest request) {
        return guarded(caller, () -> geoZoneService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ResponseObject> delete(@RequestAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE) AuthPrincipal caller,
                                                 @PathVariable String id) {
        return guarded(caller, () -> {
            geoZoneService.delete(id);
            return null;
        });
    }

    private static ResponseEntity<ResponseObject> guarded(AuthPrincipal caller, java.util.function.Supplier<Object> action) {
        if (caller == null || caller.isCustomer() || caller.isDriver()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ResponseObject.builder()
                    .status(false).errorMsg("Geo zones can only be managed by staff accounts.").build());
        }
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(action.get()).build());
    }
}
