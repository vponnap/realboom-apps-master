package com.rider.customerservice.rating.repository.jpa;

import com.rider.customerservice.rating.entity.DriverRatingFeedbackEntity;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** JPA/Postgres adapter for {@link DriverRatingFeedbackRepository}. */
@Repository
@RequiredArgsConstructor
class DriverRatingFeedbackRepositoryImpl implements DriverRatingFeedbackRepository {

    private final JpaDriverRatingFeedbackRepository jpaRepository;

    @Override
    public DriverRatingFeedbackEntity save(DriverRatingFeedbackEntity feedback) {
        return jpaRepository.save(feedback);
    }

    @Override
    public List<DriverRatingFeedbackEntity> findByCustomerId(String customerId) {
        return jpaRepository.findByCustomerId(customerId).stream()
                .filter(f -> TenantAccess.canSee(f.getTenantId()))
                .toList();
    }

    @Override
    public List<DriverRatingFeedbackEntity> findByDriverId(String driverId) {
        return jpaRepository.findByDriverId(driverId).stream()
                .filter(f -> TenantAccess.canSee(f.getTenantId()))
                .toList();
    }

    @Override
    public List<DriverRatingFeedbackEntity> findTop200ByDriverIdOrderByCreatedAtDesc(String driverId) {
        return jpaRepository.findTop200ByDriverIdOrderByCreatedAtDesc(driverId).stream()
                .filter(f -> TenantAccess.canSee(f.getTenantId()))
                .toList();
    }

    @Override
    public long countByDriverId(String driverId) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.countByDriverId(driverId, scope.unrestricted(), scope.tenantId());
    }

    @Override
    public List<DriverRatingFeedbackEntity> findByRideId(String rideId) {
        return jpaRepository.findByRideId(rideId).stream()
                .filter(f -> TenantAccess.canSee(f.getTenantId()))
                .toList();
    }

    @Override
    public void deleteByCustomerId(String customerId) {
        jpaRepository.deleteByCustomerId(customerId);
    }

    @Override
    public Double averageRatingForDriver(String driverId) {
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.averageRatingForDriver(driverId, scope.unrestricted(), scope.tenantId());
    }

    @Override
    public List<DriverRatingAggregate> aggregateByDriverIds(Collection<String> driverIds) {
        if (driverIds == null || driverIds.isEmpty()) {
            return List.of();
        }
        TenantAccess.Scope scope = TenantAccess.scope();
        return jpaRepository.aggregateByDriverIds(driverIds, scope.unrestricted(), scope.tenantId()).stream()
                .map(row -> new DriverRatingAggregate(
                        (String) row[0],
                        row[1] == null ? null : ((Number) row[1]).doubleValue(),
                        ((Number) row[2]).longValue()))
                .toList();
    }
}
