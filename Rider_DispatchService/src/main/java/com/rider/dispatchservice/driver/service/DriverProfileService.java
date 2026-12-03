package com.rider.dispatchservice.driver.service;

import com.railcab.phone.PhoneNumbers;
import com.rider.dispatchservice.security.TenantAccess;
import com.rider.dispatchservice.driver.dto.AdminUpsertDriverRequest;
import com.rider.dispatchservice.driver.dto.DriverResponse;
import com.rider.dispatchservice.driver.dto.UpsertDriverRequest;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import com.rider.dispatchservice.shared.exception.BookingException;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rider.dispatchservice.shared.exception.ConflictException;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DriverProfileService {

    private final DriverRepository driverRepository;
    private final DriverCacheService driverCacheService;
    private final DriverOnlineTimeService onlineTimeService;
    private final DriverAgePolicy agePolicy;
    private final DriverPayoutAccountService payoutAccountService;

    /**
     * Registers a driver. The optional date of birth must meet the minimum age; the optional payout account is stored
     * in the same transaction (kept out of the driver row and its cache).
     */
    @Transactional
    public DriverResponse create(UpsertDriverRequest request) {
        agePolicy.check(request.getDateOfBirth());
        DriverEntity entity = newDriverEntity(request);
        entity.setDateOfBirth(request.getDateOfBirth());
        driverRepository.save(entity);
        if (request.getPayoutAccount() != null) {
            payoutAccountService.saveForNewDriver(entity, request.getPayoutAccount());
        }
        driverCacheService.put(entity);
        return DriverResponse.from(entity);
    }

    /**
     * Builds (but does not save) a new driver row: id = caller-supplied driverId or a random
     * UUID, status OFFLINE, not online. Shared by {@link #create} and {@link #adminUpsertByPhone}.
     */
    private DriverEntity newDriverEntity(UpsertDriverRequest request) {
        String id = StringUtils.hasText(request.getDriverId())
                ? request.getDriverId()
                : UUID.randomUUID().toString();
        if (driverRepository.existsById(id)) {
            throw new ConflictException("Driver already exists: " + id);
        }
        String phoneNumber = canonicalPhone(request.getPhoneNumber());
        assertPhoneFreeInOrganization(phoneNumber, TenantAccess.stamp());
        return DriverEntity.builder()
                .id(id)
                .name(request.getName())
                .phoneNumber(phoneNumber)
                .email(request.getEmail())
                .city(request.getCity())
                .profileImageUrl(request.getProfileImageUrl())
                .vehicleType(request.getVehicleType())
                .vehicleNumber(request.getVehicleNumber())
                .vehicleModel(request.getVehicleModel())
                .licenseNumber(request.getLicenseNumber())
                .status(DriverStatus.OFFLINE)
                .isDriverOnline(false)
                .tenantId(TenantAccess.stamp())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    /**
     * Finds a driver by phone, matching any spelling from {@link PhoneNumberVariants#of}; if several
     * rows match (same number stored in different formats) the one matching the most preferred
     * variant wins.
     */
    public Optional<DriverEntity> findByPhone(String phone) {
        List<String> variants = PhoneNumberVariants.of(phone);
        if (variants.isEmpty()) {
            return Optional.empty();
        }
        TenantAccess.Scope scope = TenantAccess.scope();
        List<DriverEntity> matches = driverRepository.findByPhoneNumberIn(variants);
        return matches.stream()
                .min(Comparator.comparingInt((DriverEntity d) -> organizationRank(d, scope))
                        .thenComparingInt(d -> variants.indexOf(d.getPhoneNumber())));
    }

    /** 0 for the row to prefer: the caller's own organization's (or, for an unrestricted caller, an unowned row); 1 otherwise. */
    private static int organizationRank(DriverEntity driver, TenantAccess.Scope scope) {
        boolean unowned = !StringUtils.hasText(driver.getTenantId());
        if (scope.hasTenant()) {
            return scope.tenantId().equals(driver.getTenantId()) ? 0 : 1;
        }
        return unowned ? 0 : 1;
    }

    /** The form a phone number is written in: E.164 when it parses (a bare number is read as the default region's), else the trimmed text. */
    private static String canonicalPhone(String raw) {
        return raw == null ? null : PhoneNumbers.toE164(raw).orElse(raw.trim());
    }

    /** True when both are the same valid number, or the same text, whichever way each is written. */
    private static boolean isSameNumber(String requested, String stored) {
        if (requested.equals(stored)) {
            return true;
        }
        Optional<String> a = PhoneNumbers.toE164(requested);
        return a.isPresent() && a.equals(PhoneNumbers.toE164(stored));
    }

    /** Phone numbers are unique per organization: another driver of the same organization may not hold it. */
    private void assertPhoneFreeInOrganization(String phoneNumber, String tenantId) {
        if (StringUtils.hasText(phoneNumber) && PhoneNumberVariants.of(phoneNumber).stream()
                .anyMatch(form -> driverRepository.existsByPhoneNumberInOrganization(form, tenantId))) {
            throw new ConflictException("Driver with this phone number already exists: " + phoneNumber);
        }
    }

    /**
     * Admin (Rider_AdminAPI) upsert keyed by phone. Missing driver: created through the same
     * {@link #newDriverEntity} path as {@link #create} (UUID id, OFFLINE, offline, 0 online hours),
     * with the phone stored exactly as supplied (trimmed). Existing driver: only non-null fields are
     * applied. {@code active=false} suspends (SUSPENDED + offline); {@code active=true} lifts a
     * suspension (SUSPENDED -> OFFLINE) and otherwise leaves status alone.
     */
    @Transactional
    public DriverResponse adminUpsertByPhone(AdminUpsertDriverRequest request) {
        String vehicleType = parseVehicleType(request.getVehicleType());
        Optional<DriverEntity> existing = findByPhone(request.getPhoneNumber());
        DriverEntity entity;
        if (existing.isEmpty()) {
            UpsertDriverRequest create = new UpsertDriverRequest();
            create.setName(request.getName());
            create.setPhoneNumber(canonicalPhone(request.getPhoneNumber()));
            create.setEmail(request.getEmail());
            create.setCity(request.getCity());
            create.setVehicleType(vehicleType);
            create.setVehicleNumber(request.getVehicleNumber());
            create.setVehicleModel(request.getVehicleModel());
            entity = newDriverEntity(create);
            entity.setOnlineHoursCount(0.0);
        } else {
            entity = existing.get();
            if (request.getName() != null) entity.setName(request.getName());
            if (request.getEmail() != null) entity.setEmail(request.getEmail());
            if (request.getCity() != null) entity.setCity(request.getCity());
            if (vehicleType != null) entity.setVehicleType(vehicleType);
            if (request.getVehicleNumber() != null) entity.setVehicleNumber(request.getVehicleNumber());
            if (request.getVehicleModel() != null) entity.setVehicleModel(request.getVehicleModel());
            entity.setUpdatedAt(LocalDateTime.now());
        }
        boolean wasOnline = Boolean.TRUE.equals(entity.getIsDriverOnline());
        if (Boolean.FALSE.equals(request.getActive())) {
            entity.setStatus(DriverStatus.SUSPENDED);
            entity.setIsDriverOnline(false);
        } else if (Boolean.TRUE.equals(request.getActive()) && entity.getStatus() == DriverStatus.SUSPENDED) {
            entity.setStatus(DriverStatus.OFFLINE);
            entity.setIsDriverOnline(false);
        }
        driverRepository.save(entity);
        driverCacheService.put(entity);
        onlineTimeService.recordTransition(entity.getId(), wasOnline, Boolean.TRUE.equals(entity.getIsDriverOnline()));
        return DriverResponse.from(entity);
    }

    private static String parseVehicleType(String value) {
        try {
            return VehicleTypeCodes.normalize(value);
        } catch (IllegalArgumentException e) {
            throw new BookingException(e.getMessage());
        }
    }

    @Transactional
    public DriverResponse update(String driverId, UpsertDriverRequest request) {
        DriverEntity entity = driverRepository.findById(driverId)
                .orElseThrow(() -> new NotFoundException("Driver not found: " + driverId));
        // Callers that omit the date of birth keep the stored one; the payout account is not changed here.
        if (request.getDateOfBirth() != null) {
            agePolicy.check(request.getDateOfBirth());
            entity.setDateOfBirth(request.getDateOfBirth());
        }
        entity.setName(request.getName());
        if (request.getPhoneNumber() != null && !isSameNumber(request.getPhoneNumber(), entity.getPhoneNumber())) {
            String phoneNumber = canonicalPhone(request.getPhoneNumber());
            assertPhoneFreeInOrganization(phoneNumber, entity.getTenantId());
            entity.setPhoneNumber(phoneNumber);
        }
        entity.setEmail(request.getEmail());
        entity.setCity(request.getCity());
        entity.setProfileImageUrl(request.getProfileImageUrl());
        entity.setVehicleType(request.getVehicleType());
        entity.setVehicleNumber(request.getVehicleNumber());
        entity.setVehicleModel(request.getVehicleModel());
        entity.setLicenseNumber(request.getLicenseNumber());
        entity.setUpdatedAt(LocalDateTime.now());
        driverRepository.save(entity);
        driverCacheService.put(entity);
        return DriverResponse.from(entity);
    }

    public DriverResponse get(String driverId) {
        // The cache is not organization-aware, so a driver of another organization is screened out here.
        DriverEntity entity = driverCacheService.findById(driverId)
                .filter(driver -> TenantAccess.canSee(driver.getTenantId()))
                .orElseThrow(() -> new NotFoundException("Driver not found: " + driverId));
        return withOnlineHours(DriverResponse.from(entity));
    }

    @Transactional
    public DriverResponse updateStatus(String driverId, DriverStatus newStatus) {
        DriverEntity entity = driverRepository.findById(driverId)
                .orElseThrow(() -> new NotFoundException("Driver not found: " + driverId));
        boolean wasOnline = Boolean.TRUE.equals(entity.getIsDriverOnline());
        entity.setStatus(newStatus);
        entity.setIsDriverOnline(newStatus != DriverStatus.OFFLINE && newStatus != DriverStatus.SUSPENDED);
        entity.setLastActiveAt(LocalDateTime.now());
        entity.setUpdatedAt(LocalDateTime.now());
        driverRepository.save(entity);
        driverCacheService.put(entity);
        onlineTimeService.recordTransition(driverId, wasOnline, Boolean.TRUE.equals(entity.getIsDriverOnline()));
        return withOnlineHours(DriverResponse.from(entity));
    }

    private DriverResponse withOnlineHours(DriverResponse response) {
        return response.toBuilder().onlineHoursToday(onlineTimeService.onlineHoursToday(response.getId())).build();
    }
}
