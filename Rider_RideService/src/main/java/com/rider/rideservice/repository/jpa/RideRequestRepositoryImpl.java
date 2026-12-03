package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link RideRequestRepository}. */
@Repository
@RequiredArgsConstructor
class RideRequestRepositoryImpl implements RideRequestRepository {

    private static final String DISPUTE_STATUS = "disputeStatus";
    private static final String DISPUTE_OPENED_AT = "disputeOpenedAt";
    private static final String ID = "id";

    private final JpaRideRequestRepository jpaRepository;

    @Override
    public RideRequestEntity save(RideRequestEntity ride) {
        return jpaRepository.save(ride);
    }

    @Override
    public Optional<RideRequestEntity> findById(String rideId) {
        return jpaRepository.findById(rideId).filter(ride -> TenantAccess.canSee(ride.getTenantId()));
    }

    @Override
    public Optional<RideRequestEntity> findByIdIgnoringTenant(String rideId) {
        // Deliberately not organization-scoped: the caller checks the ride's organization (see the port's javadoc).
        return jpaRepository.findById(rideId);
    }

    @Override
    public Page<RideRequestEntity> findByCustomerId(String customerId, Pageable pageable) {
        return jpaRepository.findAll(TenantSpecifications.<RideRequestEntity>attributeEquals("customerId", customerId)
                .and(TenantSpecifications.visible()), pageable);
    }

    @Override
    public Page<RideRequestEntity> findByDriverId(String driverId, Pageable pageable) {
        return jpaRepository.findAll(TenantSpecifications.<RideRequestEntity>attributeEquals("driverId", driverId)
                .and(TenantSpecifications.visible()), pageable);
    }

    @Override
    public Page<RideRequestEntity> findByCustomerIdAndDriverId(String customerId, String driverId, Pageable pageable) {
        return jpaRepository.findAll(TenantSpecifications.<RideRequestEntity>attributeEquals("customerId", customerId)
                .and(TenantSpecifications.attributeEquals("driverId", driverId))
                .and(TenantSpecifications.visible()), pageable);
    }

    @Override
    public List<RideRequestEntity> findByCustomerIdAndStatusIn(String customerId, List<RideStatus> statuses) {
        return visibleOnly(jpaRepository.findByCustomerIdAndStatusIn(customerId, statuses));
    }

    @Override
    public List<RideRequestEntity> findByStatusAndScheduledAtBefore(RideStatus status, LocalDateTime before) {
        return visibleOnly(jpaRepository.findByStatusAndScheduledAtBefore(status, before));
    }

    @Override
    public Optional<RideRequestEntity> findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(
            String customerId, List<RideStatus> excludedStatuses) {
        // Deliberately not organization-scoped: a safety guard (account deletion) must see any in-flight ride.
        return jpaRepository.findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(customerId, excludedStatuses);
    }

    @Override
    public boolean existsByCustomerIdAndStatusIn(String customerId, List<RideStatus> statuses) {
        return jpaRepository.existsByCustomerIdAndStatusIn(customerId, statuses);
    }

    @Override
    public boolean existsByDriverIdAndStatusInAndIdNot(String driverId, List<RideStatus> statuses, String excludedRideId) {
        return jpaRepository.existsByDriverIdAndStatusInAndIdNot(driverId, statuses, excludedRideId);
    }

    @Override
    public int transitionStatusIfCurrent(String rideId, RideStatus expected, RideStatus next) {
        return jpaRepository.transitionStatusIfCurrent(rideId, expected, next);
    }

    @Override
    public List<RideRequestEntity> findScheduledDueForReminder(LocalDateTime cutoff) {
        return visibleOnly(jpaRepository.findScheduledDueForReminder(cutoff));
    }

    @Override
    public List<RideRequestEntity> findWalletRidesDueForSettlement(LocalDateTime since, java.time.Instant resolvedSince,
                                                                   LocalDateTime now, int limit) {
        return visibleOnly(jpaRepository.findWalletRidesDueForSettlement(since, resolvedSince, now, PageRequest.of(0, limit)));
    }

    @Override
    public List<RideRequestEntity> findSearchesStartedBefore(LocalDateTime before, int limit) {
        return visibleOnly(jpaRepository.findSearchesStartedBefore(before, PageRequest.of(0, limit)));
    }

    @Override
    public List<RideRequestEntity> findEarlyDropsDue(java.time.Instant now, int limit) {
        return visibleOnly(jpaRepository.findEarlyDropsDue(now, PageRequest.of(0, limit)));
    }

    @Override
    public int claimDriverNearbyNotice(String rideId, java.time.Instant now) {
        return jpaRepository.claimDriverNearbyNotice(rideId, now);
    }

    @Override
    public int claimWaitingChargeNotice(String rideId, java.time.Instant now) {
        return jpaRepository.claimWaitingChargeNotice(rideId, now);
    }

    @Override
    public int claimEarlyDropVoiceCall(String rideId, java.time.Instant now) {
        return jpaRepository.claimEarlyDropVoiceCall(rideId, now);
    }

    @Override
    public List<RideRequestEntity> findWaitingForChargeNotice(int limit) {
        return visibleOnly(jpaRepository.findWaitingForChargeNotice(PageRequest.of(0, limit)));
    }

    @Override
    public List<RideRequestEntity> findEarlyDropsAwaitingCall(int limit) {
        return visibleOnly(jpaRepository.findEarlyDropsAwaitingCall(PageRequest.of(0, limit)));
    }

    @Override
    public Page<RideRequestEntity> findDisputes(DisputeStatus status, Pageable pageable) {
        org.springframework.data.jpa.domain.Specification<RideRequestEntity> withDispute = status != null
                ? TenantSpecifications.attributeEquals(DISPUTE_STATUS, status)
                : (root, query, cb) -> cb.isNotNull(root.get(DISPUTE_STATUS));
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc(DISPUTE_OPENED_AT), Sort.Order.desc(ID)));
        return jpaRepository.findAll(withDispute.and(TenantSpecifications.visible()), sorted);
    }

    @Override
    public int fixSplit(String rideId, java.math.BigDecimal platformFee, java.math.BigDecimal driverShare, String planId,
                        Integer planVersion, LocalDateTime at) {
        return jpaRepository.fixSplit(rideId, platformFee, driverShare, planId, planVersion, at);
    }

    @Override
    public List<RideRequestEntity> findCompletedWithoutSplit(LocalDateTime since, int limit) {
        // A background job: no caller, so every organization's rides (each keeps its own tenant for the split).
        return jpaRepository.findCompletedWithoutSplit(since, PageRequest.of(0, limit));
    }

    @Override
    public List<RideRequestEntity> findSalesDueForLedger(LocalDateTime since, LocalDateTime now, int limit) {
        // A background job: no caller, so every organization's rides (each is booked under its own tenant).
        return jpaRepository.findSalesDueForLedger(since, now, PageRequest.of(0, limit));
    }

    @Override
    public int markSalePosted(String rideId, LocalDateTime at) {
        return jpaRepository.markSalePosted(rideId, at);
    }

    @Override
    public int deferSalePost(String rideId, LocalDateTime nextAt) {
        return jpaRepository.deferSalePost(rideId, nextAt);
    }

    @Override
    public List<RideRequestEntity> findCollectionsDueForPayment(LocalDateTime since, LocalDateTime now, int limit) {
        // A background job: no caller, so every organization's rides (each is recorded under its own tenant).
        return jpaRepository.findCollectionsDueForPayment(since, now, PageRequest.of(0, limit));
    }

    @Override
    public int markCollectionRecorded(String rideId, LocalDateTime at) {
        return jpaRepository.markCollectionRecorded(rideId, at);
    }

    @Override
    public int deferCollectionRecord(String rideId, LocalDateTime nextAt) {
        return jpaRepository.deferCollectionRecord(rideId, nextAt);
    }

    @Override
    public int deferSettlement(String rideId, LocalDateTime nextAt) {
        return jpaRepository.deferSettlement(rideId, nextAt);
    }

    @Override
    public int claimScheduledReminder(String rideId, LocalDateTime sentAt) {
        return jpaRepository.claimScheduledReminder(rideId, sentAt);
    }

    @Override
    public int recordFailedOtpAttempt(String rideId, int maxAttempts, LocalDateTime lockUntil) {
        return jpaRepository.recordFailedOtpAttempt(rideId, maxAttempts, lockUntil);
    }

    @Override
    public int resetOtpAttempts(String rideId) {
        return jpaRepository.resetOtpAttempts(rideId);
    }

    /** Drops rides of another organization from a result list (a no-op for backend callers and background jobs). */
    private static List<RideRequestEntity> visibleOnly(List<RideRequestEntity> rides) {
        return rides.stream().filter(ride -> TenantAccess.canSee(ride.getTenantId())).toList();
    }
}
