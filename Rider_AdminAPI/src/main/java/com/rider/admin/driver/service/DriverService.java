package com.rider.admin.driver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.phone.PhoneNumbers;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.driver.model.Driver;
import com.rider.admin.driver.repository.DriverRepository;
import com.rider.admin.integration.dispatch.DispatchServiceClient;
import com.rider.admin.integration.dms.DmsClient;
import com.rider.admin.integration.uam.UamClient;
import com.rider.admin.integration.uam.UamUserSummary;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.DriverStatus;
import com.rider.admin.shared.enums.VehicleType;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.vendor.repository.VendorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Admin-side driver lifecycle (approve/reject/suspend/reactivate/bgv-clear) plus the admin-
 * initiated manual onboarding wizard. AdminAPI owns this record's approval state; the
 * operational record (ride-matching eligibility, online status, vehicle in use) lives in
 * Rider_DispatchService and is synced via DispatchServiceClient on every transition below; KYC
 * documents are read live from Rider_DMS, never stored locally.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DriverService {

    private final DriverRepository driverRepository;
    private final AuditService auditService;
    private final VendorRepository vendorRepository;
    private final UamClient uamClient;
    private final DmsClient dmsClient;
    private final DispatchServiceClient dispatchServiceClient;
    private final DriverBgvResolver bgvResolver;

    public PageResponse<Map<String, Object>> findPending(String vendorId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(driverRepository.findPendingDrivers(vendorId, pageable).map(this::toResponse));
    }

    /**
     * The "All drivers" list. With no status or vendor filter it is Dispatch's driver table (every driver that has
     * ever signed in, which is where drivers registered through the driver app live), each row carrying the admin
     * approval state when this registry knows the phone. A status/vendor filter, or Dispatch being unreachable, falls
     * back to the admin registry alone.
     */
    public PageResponse<Map<String, Object>> findAll(String search, DriverStatus status, String vendorId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        if (status == null && (vendorId == null || vendorId.isBlank())) {
            try {
                return findAllFromDispatch(search, page, size);
            } catch (RuntimeException e) {
                log.warn("Dispatch driver list unavailable, falling back to the admin registry: {}", e.getMessage());
            }
        }
        PageResponse<Map<String, Object>> rows = PageResponse.of(driverRepository.findAll(search, status, vendorId, pageable).map(this::toResponse));
        bgvResolver.apply(rows.getContent());
        return rows;
    }

    private PageResponse<Map<String, Object>> findAllFromDispatch(String search, int page, int size) {
        JsonNode body = dispatchServiceClient.driversPage(search, page, size);
        List<Map<String, Object>> rows = new ArrayList<>();
        long total = 0;
        if (body != null) {
            total = body.path("totalElements").asLong(0);
            body.path("content").forEach(node -> rows.add(toResponse(node)));
        }
        PageResponse<Map<String, Object>> response = new PageResponse<>();
        bgvResolver.apply(rows);
        response.setContent(rows);
        response.setTotalElements(total);
        response.setPageSize(size);
        response.setCurrentPage(page);
        response.setTotalPages(size <= 0 ? 0 : (int) ((total + size - 1) / size));
        response.setFirst(page == 0);
        response.setLast((long) (page + 1) * size >= total);
        return response;
    }

    /** A Dispatch driver as the admin list row, using the admin registry's approval state when the phone is known. */
    private Map<String, Object> toResponse(JsonNode dispatch) {
        String phone = dispatch.path("phoneNumber").asText(null);
        Optional<Driver> registered = phone == null ? Optional.empty() : driverRepository.findByAnyPhoneForm(phone);
        if (registered.isPresent()) {
            Map<String, Object> row = new LinkedHashMap<>(toResponse(registered.get()));
            row.put("dispatch_driver_id", dispatch.path("id").asText(null));
            row.put("online", dispatch.path("isDriverOnline").asBoolean(false));
            return row;
        }
        String id = dispatch.path("id").asText(null);
        String name = dispatch.path("name").asText(null);
        String vehicleType = dispatch.path("vehicleType").asText(null);
        String vehicleNumber = dispatch.path("vehicleNumber").asText(null);
        String status = "SUSPENDED".equals(dispatch.path("status").asText()) ? "suspended" : "active";
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        row.put("driver_id", id);
        row.put("dispatch_driver_id", id);
        row.put("fullName", name);
        row.put("name", name);
        row.put("phoneNumber", phone);
        row.put("phone", phone);
        row.put("email", dispatch.path("email").asText(null));
        row.put("status", status);
        row.put("kyc_status", status);
        row.put("preferredVehicleType", vehicleType);
        row.put("vehicle_type", vehicleType);
        row.put("vehicle_number", vehicleNumber);
        row.put("currentVehicleId", vehicleNumber);
        row.put(DriverBgvConstants.BGV_STATUS_FIELD, DriverBgvConstants.PENDING);
        row.put("vendorDriver", false);
        row.put("documents", List.of());
        row.put("documents_uploaded", 0);
        row.put("online", dispatch.path("isDriverOnline").asBoolean(false));
        row.put("createdAt", dispatch.path("createdAt").asText(null));
        row.put("updatedAt", dispatch.path("updatedAt").asText(null));
        return row;
    }

    public Map<String, Object> findById(String id, String callerAdminUserId) {
        Optional<Driver> registered = driverRepository.findById(id);
        if (registered.isEmpty()) {
            // A driver that only exists in Dispatch (never went through admin onboarding): show its operational record.
            JsonNode dispatch = dispatchServiceClient.driversByIds(List.of(id)).get(id);
            if (dispatch == null) {
                throw riderException.notFound("Driver");
            }
            Map<String, Object> response = new LinkedHashMap<>(toResponse(dispatch));
            response.put("dms_documents", List.of());
            bgvResolver.apply(List.of(response));
            return response;
        }
        Driver driver = registered.get();
        Map<String, Object> response = new LinkedHashMap<>(toResponse(driver));
        bgvResolver.apply(List.of(response));
        try {
            response.put("dms_documents", dmsClient.listForDriver(id, callerAdminUserId));
        } catch (Exception e) {
            log.warn("DMS document listing failed for driver {}: {}", id, e.getMessage());
            response.put("dms_documents", List.of());
        }
        return response;
    }

    public Map<String, Object> sendOnboardingOtp(String phone) {
        String normalizedPhone = normalizePhone(phone);
        // No real SMS gateway wired for admin-initiated onboarding yet -- same stub behavior as
        // before this domain was rebuilt; verifyOnboardingOtp only checks OTP format, not a value.
        return Map.of("phone", normalizedPhone, "otp_sent", true, "message", "OTP sent");
    }

    public Map<String, Object> verifyOnboardingOtp(String phone, String otp) {
        String normalizedPhone = normalizePhone(phone);
        if (otp == null || otp.isBlank() || otp.length() != 4) {
            throw riderException.badRequest("Enter the 4-digit OTP");
        }
        Driver driver = driverRepository.findByAnyPhoneForm(normalizedPhone).orElseGet(() -> {
            Driver created = new Driver();
            created.setPhoneNumber(normalizedPhone);
            created.setStatus(DriverStatus.REGISTERED);
            return driverRepository.save(created);
        });
        return Map.of(
                "driver_id", driver.getId(),
                "status", statusValue(driver.getStatus()),
                "onboarding_token", driver.getId());
    }

    public Map<String, Object> registerOnboardingDriver(Map<String, Object> body) {
        String driverId = string(body.get("driver_id"));
        Driver driver = driverId == null || driverId.isBlank()
                ? driverRepository.findByAnyPhoneForm(normalizePhone(string(body.get("phone"))))
                        .orElseThrow(() -> riderException.notFound("Driver"))
                : driverRepository.findByIdOrThrow(driverId);

        driver.setFullName(requiredString(body, "name"));
        driver.setEmail(requiredString(body, "email"));
        String vendorId = string(body.get("vendor_id"));
        if (vendorId != null && !vendorId.isBlank()) {
            driver.setVendorDriver(true);
            driver.setVendorId(vendorId);
        }
        VehicleType vehicleType = parseVehicleType(string(body.get("vehicle_type")));
        driver.setPreferredVehicleType(vehicleType);
        String vehicleNumber = string(body.get("vehicle_number"));
        if (vehicleNumber != null && !vehicleNumber.isBlank()) {
            driver.setCurrentVehicleId(vehicleNumber);
        }
        driver.setStatus(DriverStatus.REGISTERED);
        driverRepository.save(driver);

        // Create the operational DispatchService profile up front (OFFLINE, not yet active) so
        // it exists from first registration rather than only materializing at approval time.
        dispatchServiceClient.upsertByPhone(driver.getPhoneNumber(), driver.getFullName(), driver.getEmail(),
                vehicleType != null ? vehicleType.name() : null, driver.getCurrentVehicleId(), null);

        return onboardingStatus(driver);
    }

    public Map<String, Object> getOnboardingStatus(String driverId) {
        return onboardingStatus(driverRepository.findByIdOrThrow(driverId));
    }

    public Driver approve(String id, AuthContext auth) {
        Driver driver = driverRepository.findByIdOrThrow(id);
        if (driver.getStatus() != DriverStatus.DOCS_VERIFIED
                && driver.getStatus() != DriverStatus.BGV_IN_PROGRESS
                && driver.getStatus() != DriverStatus.UNDER_REVIEW) {
            throw riderException.badRequest("Driver is not in an approvable state");
        }
        checkUamIdentity(driver);
        driver.setStatus(DriverStatus.ACTIVE);
        driverRepository.save(driver);
        syncDispatch(driver, true);
        auditService.log(auth.getUserId(), auth.getRole(), "driver.approve", "Driver", id, null, null, true, null, null, null);
        return driver;
    }

    public Driver reject(String id, String reason, AuthContext auth) {
        Driver driver = driverRepository.findByIdOrThrow(id);
        if (driver.getStatus() == DriverStatus.ACTIVE) {
            throw riderException.badRequest("Cannot reject an already-active driver");
        }
        driver.setStatus(DriverStatus.REJECTED);
        driver.setRejectionReason(reason);
        driverRepository.save(driver);
        auditService.log(auth.getUserId(), auth.getRole(), "driver.reject", "Driver", id, null, null, true, null, null, null);
        return driver;
    }

    public Driver suspend(String id, String reason, AuthContext auth) {
        Driver driver = driverRepository.findByIdOrThrow(id);
        if (driver.getStatus() != DriverStatus.ACTIVE) {
            throw riderException.badRequest("Only active drivers can be suspended");
        }
        driver.setStatus(DriverStatus.SUSPENDED);
        driver.setSuspensionReason(reason);
        driver.setSuspendedBy(auth.getUserId());
        driver.setSuspendedAt(Instant.now());
        driverRepository.save(driver);
        syncDispatch(driver, false);
        auditService.log(auth.getUserId(), auth.getRole(), "driver.suspend", "Driver", id, null, null, true, null, null, null);
        return driver;
    }

    public Driver reactivate(String id, AuthContext auth) {
        Driver driver = driverRepository.findByIdOrThrow(id);
        if (driver.getStatus() != DriverStatus.SUSPENDED) {
            throw riderException.badRequest("Driver is not suspended");
        }
        driver.setStatus(DriverStatus.ACTIVE);
        driver.setSuspensionReason(null);
        driverRepository.save(driver);
        syncDispatch(driver, true);
        auditService.log(auth.getUserId(), auth.getRole(), "driver.reactivate", "Driver", id, null, null, true, null, null, null);
        return driver;
    }

    public Driver clearBgv(String id, AuthContext auth) {
        Driver driver = driverRepository.findByIdOrThrow(id);
        driver.setBgvCleared(true);
        driver.setBgvClearedBy(auth.getUserId());
        driver.setBgvClearedAt(Instant.now());
        driver.setStatus(DriverStatus.ACTIVE);
        driverRepository.save(driver);
        syncDispatch(driver, true);
        auditService.log(auth.getUserId(), auth.getRole(), "driver.bgv_clear", "Driver", id, null, null, true, null, null, null);
        return driver;
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void syncDispatch(Driver driver, boolean active) {
        dispatchServiceClient.upsertByPhone(driver.getPhoneNumber(), driver.getFullName(), driver.getEmail(),
                driver.getPreferredVehicleType() != null ? driver.getPreferredVehicleType().name() : null,
                driver.getCurrentVehicleId(), active);
    }

    /** Best-effort UAM identity verification aid: informational only, never a gate on approval. */
    private void checkUamIdentity(Driver driver) {
        try {
            Optional<UamUserSummary> uamUser = uamClient.findByPhone(driver.getPhoneNumber());
            if (uamUser.isPresent()) {
                log.info("Driver {} has a linked UAM identity (userId={}, roles={})",
                        driver.getId(), uamUser.get().id(), uamUser.get().roles());
            } else {
                log.info("Driver {} has no linked UAM identity found for phone {}", driver.getId(), driver.getPhoneNumber());
            }
        } catch (Exception e) {
            log.warn("UAM identity check failed for driver {}: {}", driver.getId(), e.getMessage());
        }
    }

    private Map<String, Object> toResponse(Driver driver) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", driver.getId());
        response.put("driver_id", driver.getId());
        response.put("fullName", driver.getFullName());
        response.put("name", driver.getFullName());
        response.put("phoneNumber", driver.getPhoneNumber());
        response.put("phone", driver.getPhoneNumber());
        response.put("email", driver.getEmail());
        response.put("status", statusValue(driver.getStatus()));
        response.put("kyc_status", statusValue(driver.getStatus()));
        String vehicleType = driver.getPreferredVehicleType() != null ? driver.getPreferredVehicleType().name() : null;
        response.put("preferredVehicleType", vehicleType);
        response.put("vehicle_type", vehicleType);
        response.put("vehicle_number", driver.getCurrentVehicleId());
        response.put("currentVehicleId", driver.getCurrentVehicleId());
        response.put(DriverBgvConstants.BGV_STATUS_FIELD, driver.isBgvCleared() ? DriverBgvConstants.CLEARED : DriverBgvConstants.PENDING);
        response.put("vendorDriver", driver.isVendorDriver());
        response.put("vendorId", driver.getVendorId());
        response.put("vendor_id", driver.getVendorId());
        response.put("vendor_name", vendorName(driver.getVendorId()));
        response.put("documents", List.of());
        response.put("documents_uploaded", 0);
        response.put("totalRides", driver.getTotalRides());
        response.put("totalEarnings", driver.getTotalEarnings());
        response.put("rating", driver.getRating());
        response.put("createdAt", driver.getCreatedAt());
        response.put("updatedAt", driver.getUpdatedAt());
        return response;
    }

    private String vendorName(String vendorId) {
        if (vendorId == null || vendorId.isBlank()) {
            return null;
        }
        return vendorRepository.findById(vendorId)
                .map(vendor -> vendor.getBusinessName() == null || vendor.getBusinessName().isBlank()
                        ? vendor.getId()
                        : vendor.getBusinessName())
                .orElse(vendorId);
    }

    private Map<String, Object> onboardingStatus(Driver driver) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("registered", driver.getFullName() != null && !driver.getFullName().isBlank());
        response.put("driver_id", driver.getId());
        response.put("status", statusValue(driver.getStatus()));
        response.put("kyc_status", statusValue(driver.getStatus()));
        response.put("documents_uploaded", 0);
        response.put("documents", Map.of());
        response.put("name", driver.getFullName());
        response.put("email", driver.getEmail());
        response.put("vehicle_type", driver.getPreferredVehicleType() == null ? null : driver.getPreferredVehicleType().name());
        response.put("vehicle_number", driver.getCurrentVehicleId());
        response.put("vendor_id", driver.getVendorId());
        response.put("vendor_name", vendorName(driver.getVendorId()));
        response.put("all_docs_submitted", false);
        response.put("auto_approved", false);
        return response;
    }

    private VehicleType parseVehicleType(String vehicleType) {
        if (vehicleType == null || vehicleType.isBlank()) {
            return null;
        }
        String normalized = normalizeKey(vehicleType);
        try {
            return VehicleType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw riderException.badRequest("Unsupported vehicle type " + vehicleType);
        }
    }

    private String normalizePhone(String phone) {
        return PhoneNumbers.toE164(phone)
                .orElseThrow(() -> riderException.badRequest("Enter a valid phone number, with the country code if it is not an Indian number"));
    }

    private String normalizeKey(String value) {
        return value == null ? "" : value.trim().replace('-', '_').replace(' ', '_').toUpperCase();
    }

    private String requiredString(Map<String, Object> body, String key) {
        String value = string(body.get(key));
        if (value == null || value.isBlank()) {
            throw riderException.badRequest(key + " is required");
        }
        return value.trim();
    }

    private String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String statusValue(DriverStatus status) {
        return status == null ? "" : status.name().toLowerCase();
    }
}
