package com.rider.driverearningsservice.payout.repository.jpa;

import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/** JPA/Postgres adapter for {@link DriverPayoutRepository}. */
@Repository
@RequiredArgsConstructor
class DriverPayoutRepositoryImpl implements DriverPayoutRepository {

    private final JpaDriverPayoutRepository jpaRepository;

    @Override
    public DriverPayoutEntity save(DriverPayoutEntity payout) {
        return jpaRepository.save(payout);
    }

    @Override
    public boolean existsByDriverIdAndStatus(String driverId, String status) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.existsByDriverIdAndStatus(driverId, status, scope.unrestricted(), scope.tenantId());
    }

    @Override
    public List<DriverPayoutEntity> findTop50ByDriverIdOrderByRequestedAtDesc(String driverId) {
        return jpaRepository.findTop50ByDriverIdOrderByRequestedAtDesc(driverId).stream()
                .filter(p -> TenantAccess.canSee(p.getTenantId()))
                .toList();
    }

    @Override
    public BigDecimal sumCompletedAmountByDriverId(String driverId) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.sumCompletedAmountByDriverId(driverId, scope.unrestricted(), scope.tenantId());
    }

    @Override
    public org.springframework.data.domain.Page<DriverPayoutEntity> findForStaff(String status, int page, int size) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.findForStaff(status, scope.unrestricted(), scope.tenantId(),
                org.springframework.data.domain.PageRequest.of(page, size));
    }

    @Override
    public java.util.Optional<DriverPayoutEntity> findById(String id) {
        return jpaRepository.findById(id).filter(p -> TenantAccess.canSee(p.getTenantId()));
    }

    @Override
    public int process(String id, String from, String to, String utr, String note, java.time.LocalDateTime at) {
        return jpaRepository.process(id, from, to, utr, note, at);
    }
}
