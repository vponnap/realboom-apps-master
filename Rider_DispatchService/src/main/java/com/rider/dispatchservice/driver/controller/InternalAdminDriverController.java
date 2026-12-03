package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.dto.AdminUpsertDriverRequest;
import com.rider.dispatchservice.driver.dto.DriverEventSummaryResponse;
import com.rider.dispatchservice.driver.dto.DriverPageResponse;
import com.rider.dispatchservice.driver.dto.DriverResponse;
import com.rider.dispatchservice.driver.dto.DriverStatsResponse;
import com.rider.dispatchservice.driver.service.DriverProfileService;
import com.rider.dispatchservice.driver.service.InternalAdminDriverService;
import com.rider.dispatchservice.shared.dto.ResponseObject;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Service-to-service endpoints for Rider_AdminAPI (replacing its legacy Mongo reads/writes of
 * the booking system's {@code drivers} / {@code driver_ride_request_events} collections).
 * Secured by the {@code X-Rider-Service-Token} header (ROLE_SERVICE, see SecurityConfig /
 * ServiceAuthenticationFilter). Success bodies are raw JSON (not wrapped in ResponseObject);
 * errors use the service-wide ResponseObject error shape.
 */
@RestController
@RequestMapping(DriverConstants.INTERNAL_ADMIN_API_PATH)
@RequiredArgsConstructor
public class InternalAdminDriverController {

    private final DriverProfileService driverProfileService;
    private final InternalAdminDriverService internalAdminDriverService;

    @GetMapping("/drivers/by-phone")
    public DriverResponse getByPhone(@RequestParam("phone") String phone) {
        return driverProfileService.findByPhone(phone)
                .map(DriverResponse::from)
                .orElseThrow(() -> new NotFoundException("Driver not found for phone: " + phone));
    }

    @GetMapping("/drivers")
    public List<DriverResponse> bulkLookup(@RequestParam(value = "phones", required = false) List<String> phones,
                                           @RequestParam(value = "ids", required = false) List<String> ids) {
        return internalAdminDriverService.bulkLookup(phones, ids);
    }

    /** Paged list of every operational driver; {@code search} matches name, phone, e-mail or vehicle number. */
    @GetMapping("/drivers/page")
    public DriverPageResponse page(@RequestParam(value = "search", required = false) String search,
                                   @RequestParam(value = "page", defaultValue = "0") int page,
                                   @RequestParam(value = "size", defaultValue = "20") int size) {
        return internalAdminDriverService.page(search, page, size);
    }

    /** Driver counts (total, per status, online, created in a window) for the admin dashboards. */
    @GetMapping("/drivers/stats")
    public DriverStatsResponse stats(@RequestParam(value = "createdFrom", required = false) Instant createdFrom,
                                     @RequestParam(value = "createdTo", required = false) Instant createdTo) {
        return internalAdminDriverService.stats(createdFrom, createdTo);
    }

    @PutMapping("/drivers/by-phone")
    public DriverResponse upsertByPhone(@Valid @RequestBody AdminUpsertDriverRequest request) {
        return driverProfileService.adminUpsertByPhone(request);
    }

    @GetMapping("/driver-events/summary")
    public List<DriverEventSummaryResponse> eventSummary(
            @RequestParam(value = "driverIds", required = false) List<String> driverIds) {
        return internalAdminDriverService.eventSummary(driverIds);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ResponseObject> handleMissingParam(MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).errorMsg("Missing required parameter: " + ex.getParameterName()).build());
    }

    /** Concurrent create of the same phone hitting the drivers.phone_number UNIQUE constraint. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ResponseObject> handleIntegrityViolation(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseObject.builder()
                .status(false).errorMsg("Driver with this phone number already exists (concurrent write); retry.")
                .build());
    }
}
