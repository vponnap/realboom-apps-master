package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.security.OrganizationRowChooser;
import com.rider.dispatchservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** JPA/Postgres adapter for {@link DriverRepository}. */
@Repository
@RequiredArgsConstructor
class DriverRepositoryImpl implements DriverRepository {

    private final JpaDriverRepository jpaRepository;

    @Override
    public DriverEntity save(DriverEntity driver) {
        return jpaRepository.save(driver);
    }

    @Override
    public Optional<DriverEntity> findById(String driverId) {
        return jpaRepository.findById(driverId).filter(driver -> TenantAccess.canSee(driver.getTenantId()));
    }

    @Override
    public boolean existsById(String driverId) {
        return jpaRepository.existsById(driverId);
    }

    @Override
    public Optional<DriverEntity> findByPhoneNumber(String phoneNumber) {
        return OrganizationRowChooser.choose(jpaRepository.findByPhoneNumberOrderByCreatedAtAsc(phoneNumber),
                DriverEntity::getTenantId, TenantAccess.scope());
    }

    @Override
    public List<DriverEntity> findByPhoneNumberIn(Collection<String> phoneNumbers) {
        TenantAccess.Scope scope = TenantAccess.scope();
        Map<String, List<DriverEntity>> byPhone = new LinkedHashMap<>();
        for (DriverEntity driver : jpaRepository.findByPhoneNumberInOrderByCreatedAtAsc(phoneNumbers)) {
            byPhone.computeIfAbsent(driver.getPhoneNumber(), phone -> new ArrayList<>()).add(driver);
        }
        return byPhone.values().stream()
                .map(rows -> OrganizationRowChooser.choose(rows, DriverEntity::getTenantId, scope))
                .flatMap(Optional::stream)
                .toList();
    }

    @Override
    public boolean existsByPhoneNumberInOrganization(String phoneNumber, String tenantId) {
        return StringUtils.hasText(tenantId)
                ? jpaRepository.existsByPhoneNumberAndTenantId(phoneNumber, tenantId)
                : jpaRepository.existsByPhoneNumberAndTenantIdIsNull(phoneNumber);
    }

    @Override
    public List<DriverEntity> findAllById(Collection<String> driverIds) {
        return visibleOnly(jpaRepository.findAllById(driverIds));
    }

    @Override
    public int transitionStatus(String driverId, DriverStatus expected, DriverStatus next, LocalDateTime now) {
        boolean online = next != DriverStatus.OFFLINE && next != DriverStatus.SUSPENDED;
        return jpaRepository.transitionStatus(driverId, expected, next, online, now);
    }

    @Override
    public Page<DriverEntity> search(String search, Pageable pageable) {
        String pattern = search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase() + "%";
        Specification<DriverEntity> spec = TenantSpecifications.visible();
        if (pattern != null) {
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("phoneNumber")), pattern),
                    cb.like(cb.lower(root.get("vehicleNumber")), pattern),
                    cb.like(cb.lower(root.get("email")), pattern)));
        }
        return jpaRepository.findAll(spec, pageable);
    }

    @Override
    public long count() {
        return jpaRepository.count(TenantSpecifications.<DriverEntity>visible());
    }

    @Override
    public List<Object[]> countGroupByStatus() {
        TenantAccess.Scope scope = TenantAccess.scope();
        if (scope.unrestricted()) {
            return jpaRepository.countGroupByStatus();
        }
        return scope.hasTenant()
                ? jpaRepository.countGroupByStatusForTenant(scope.tenantId())
                : jpaRepository.countGroupByStatusUnowned();
    }

    @Override
    public long countByIsDriverOnlineTrue() {
        return jpaRepository.count(TenantSpecifications.<DriverEntity>attributeEquals("isDriverOnline", true)
                .and(TenantSpecifications.visible()));
    }

    @Override
    public long countByCreatedAtWithin(LocalDateTime from, LocalDateTime to) {
        Specification<DriverEntity> spec = TenantSpecifications.visible();
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("createdAt"), to));
        }
        return jpaRepository.count(spec);
    }

    /** Drops drivers of another organization from a result list (a no-op for backend callers and background jobs). */
    private static List<DriverEntity> visibleOnly(List<DriverEntity> drivers) {
        return drivers.stream().filter(driver -> TenantAccess.canSee(driver.getTenantId())).toList();
    }
}
