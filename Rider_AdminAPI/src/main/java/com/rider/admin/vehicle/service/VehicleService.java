package com.rider.admin.vehicle.service;

import com.rider.admin.audit.service.AuditService;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.VehicleStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.vehicle.model.Vehicle;
import com.rider.admin.vehicle.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final AuditService auditService;

    public Vehicle register(Vehicle vehicle, AuthContext auth) {
        if (vehicleRepository.findByVehicleNumber(vehicle.getVehicleNumber()).isPresent()) {
            throw riderException.conflict("Vehicle number already registered");
        }
        vehicle.setStatus(VehicleStatus.PENDING_VERIFICATION);
        Vehicle saved = vehicleRepository.save(vehicle);
        auditService.log(auth.getUserId(), auth.getRole(), "vehicle.register", "Vehicle", saved.getId(), null, null, true, null, null, null);
        return saved;
    }

    public PageResponse<Vehicle> findAll(String search, VehicleStatus status, String vendorId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(vehicleRepository.findAll(search, status, vendorId, pageable));
    }

    public Vehicle findById(String id) {
        return vehicleRepository.findByIdOrThrow(id);
    }

    public Vehicle verify(String id, AuthContext auth) {
        Vehicle vehicle = vehicleRepository.findByIdOrThrow(id);
        vehicle.setStatus(VehicleStatus.VERIFIED);
        vehicle.setVerifiedBy(auth.getUserId());
        vehicle.setVerifiedAt(Instant.now());
        vehicleRepository.save(vehicle);
        auditService.log(auth.getUserId(), auth.getRole(), "vehicle.verify", "Vehicle", id, null, null, true, null, null, null);
        return vehicle;
    }

    public Vehicle activate(String id, AuthContext auth) {
        Vehicle vehicle = vehicleRepository.findByIdOrThrow(id);
        if (vehicle.getStatus() != VehicleStatus.VERIFIED) {
            throw riderException.badRequest("Vehicle must be verified before activation");
        }
        vehicle.setStatus(VehicleStatus.ACTIVE);
        vehicleRepository.save(vehicle);
        return vehicle;
    }

    public Vehicle deactivate(String id, AuthContext auth) {
        Vehicle vehicle = vehicleRepository.findByIdOrThrow(id);
        vehicle.setStatus(VehicleStatus.INACTIVE);
        vehicleRepository.save(vehicle);
        auditService.log(auth.getUserId(), auth.getRole(), "vehicle.deactivate", "Vehicle", id, null, null, true, null, null, null);
        return vehicle;
    }

    public Vehicle updateLocation(String id, double lat, double lng) {
        Vehicle vehicle = vehicleRepository.findByIdOrThrow(id);
        vehicle.setLatitude(lat);
        vehicle.setLongitude(lng);
        vehicle.setLocationUpdatedAt(Instant.now());
        return vehicleRepository.save(vehicle);
    }

    public Map<String, List<Map<String, Object>>> getMaintenanceAlerts(int days) {
        Instant now = Instant.now();
        Instant threshold = now.plus(days, ChronoUnit.DAYS);
        List<Map<String, Object>> alerts = new ArrayList<>();

        // Only vehicles with a document due by the threshold are read; addExpiryAlert still applies the exact rule.
        vehicleRepository.findWithAnyExpiryOnOrBefore(threshold)
                .forEach(vehicle -> {
                    addExpiryAlert(alerts, vehicle, "insurance", vehicle.getInsuranceExpiry(), now, threshold);
                    addExpiryAlert(alerts, vehicle, "fitness", vehicle.getFitnessExpiry(), now, threshold);
                    addExpiryAlert(alerts, vehicle, "permit", vehicle.getPermitExpiry(), now, threshold);
                });

        return Map.of("alerts", alerts);
    }

    private String normalizeKey(String value) {
        return value == null ? "" : value.trim().replace('-', '_').replace(' ', '_').toUpperCase();
    }

    private void addExpiryAlert(List<Map<String, Object>> alerts, Vehicle vehicle, String type,
                                Instant expiry, Instant now, Instant threshold) {
        if (expiry == null || expiry.isAfter(threshold)) {
            return;
        }
        long daysRemaining = ChronoUnit.DAYS.between(now, expiry);
        alerts.add(Map.of(
                "vehicleId", vehicle.getId(),
                "vehicleNumber", vehicle.getVehicleNumber() == null ? "" : vehicle.getVehicleNumber(),
                "alertType", type,
                "expiryDate", expiry,
                "daysRemaining", daysRemaining
        ));
    }
}
