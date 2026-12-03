package com.rider.admin.vendor.service;

import com.rider.admin.audit.service.AuditService;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.VendorStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.vendor.model.Vendor;
import com.rider.admin.vendor.repository.VendorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VendorService {

    private final VendorRepository vendorRepository;
    private final AuditService auditService;

    public PageResponse<Map<String, Object>> findPendingApproval(int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(vendorRepository.findPendingApproval(pageable).map(this::toResponse));
    }

    public PageResponse<Map<String, Object>> findAll(VendorStatus status, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(status != null
                ? vendorRepository.findByStatus(status, pageable).map(this::toResponse)
                : vendorRepository.findAll(pageable).map(this::toResponse));
    }

    public Map<String, Object> findById(String id) {
        return toResponse(vendorRepository.findByIdOrThrow(id));
    }

    public Map<String, Object> registerPublicVendor(Map<String, Object> body) {
        String email = requiredString(body, "email").toLowerCase(Locale.ROOT);
        vendorRepository.findByEmail(email).ifPresent(existing -> {
            throw riderException.conflict("A vendor application already exists for this email");
        });

        Vendor vendor = new Vendor();
        vendor.setBusinessName(requiredString(body, "business_name"));
        vendor.setOwnerName(requiredString(body, "owner_name"));
        vendor.setEmail(email);
        vendor.setPhoneNumber(requiredString(body, "phone"));
        vendor.setCity(requiredString(body, "city"));
        vendor.setGstNumberEncrypted(requiredString(body, "gst_number"));
        vendor.setPanEncrypted(requiredString(body, "pan_number"));
        vendor.setExpectedFleetSize(intValue(body.get("expected_fleet_size")));
        vendor.setVehicleTypes(stringList(body.get("vehicle_types")));
        vendor.setStatus(VendorStatus.PENDING_REVIEW);

        Object bankDetails = body.get("bank_details");
        if (bankDetails instanceof Map<?, ?> bankMap) {
            vendor.setBankAccountName(stringValue(bankMap.get("account_name")));
            vendor.setBankAccountEncrypted(stringValue(bankMap.get("account_number")));
            vendor.setIfscCode(stringValue(bankMap.get("ifsc")));
        }

        Vendor saved = vendorRepository.save(vendor);
        return toResponse(saved);
    }

    public Vendor approve(String id, AuthContext auth) {
        Vendor vendor = vendorRepository.findByIdOrThrow(id);
        if (vendor.getStatus() != VendorStatus.PENDING_REVIEW) {
            throw riderException.badRequest("Vendor is not pending review");
        }
        vendor.setStatus(VendorStatus.APPROVED);
        vendor.setApprovedBy(auth.getUserId());
        vendor.setApprovedAt(Instant.now());
        vendorRepository.save(vendor);
        auditService.log(auth.getUserId(), auth.getRole(), "vendor.approve", "Vendor", id, null, null, true, null, null, null);
        return vendor;
    }

    public Vendor reject(String id, String reason, AuthContext auth) {
        Vendor vendor = vendorRepository.findByIdOrThrow(id);
        vendor.setStatus(VendorStatus.REJECTED);
        vendor.setRejectionReason(reason);
        vendorRepository.save(vendor);
        auditService.log(auth.getUserId(), auth.getRole(), "vendor.reject", "Vendor", id, null, null, true, null, null, null);
        return vendor;
    }

    public Vendor suspend(String id, AuthContext auth) {
        Vendor vendor = vendorRepository.findByIdOrThrow(id);
        if (vendor.getStatus() != VendorStatus.APPROVED) {
            throw riderException.badRequest("Only approved vendors can be suspended");
        }
        vendor.setStatus(VendorStatus.SUSPENDED);
        vendorRepository.save(vendor);
        auditService.log(auth.getUserId(), auth.getRole(), "vendor.suspend", "Vendor", id, null, null, true, null, null, null);
        return vendor;
    }

    private Map<String, Object> toResponse(Vendor vendor) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", vendor.getId());
        response.put("vendor_id", vendor.getId());
        response.put("application_number", vendor.getId());
        response.put("businessName", vendor.getBusinessName());
        response.put("business_name", vendor.getBusinessName());
        response.put("owner_name", vendor.getOwnerName());
        response.put("email", vendor.getEmail());
        response.put("phoneNumber", vendor.getPhoneNumber());
        response.put("phone", vendor.getPhoneNumber());
        response.put("city", vendor.getCity());
        response.put("gst_number", vendor.getGstNumberEncrypted());
        response.put("pan_number", vendor.getPanEncrypted());
        response.put("status", vendor.getStatus() == null ? null : vendor.getStatus().name().toLowerCase(Locale.ROOT));
        response.put("total_vehicles", vendor.getTotalVehicles());
        response.put("driver_count", vendor.getTotalDrivers());
        response.put("total_earnings", vendor.getTotalEarnings());
        response.put("total_rides", 0);
        response.put("expected_fleet_size", vendor.getExpectedFleetSize());
        response.put("vehicle_types", vendor.getVehicleTypes());

        Map<String, Object> bankDetails = new LinkedHashMap<>();
        bankDetails.put("account_name", vendor.getBankAccountName());
        bankDetails.put("account_number", vendor.getBankAccountEncrypted());
        bankDetails.put("ifsc", vendor.getIfscCode());
        response.put("bank_details", bankDetails);
        return response;
    }

    private String requiredString(Map<String, Object> body, String key) {
        String value = stringValue(body.get(key));
        if (value.isBlank()) {
            throw riderException.badRequest(key + " is required");
        }
        return value;
    }

    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(stringValue(value));
        } catch (NumberFormatException ex) {
            throw riderException.badRequest("expected_fleet_size must be a number");
        }
    }

    private List<String> stringList(Object value) {
        if (!(value instanceof List<?> values)) {
            return List.of();
        }
        return values.stream()
                .map(this::stringValue)
                .filter(item -> !item.isBlank())
                .toList();
    }
}
