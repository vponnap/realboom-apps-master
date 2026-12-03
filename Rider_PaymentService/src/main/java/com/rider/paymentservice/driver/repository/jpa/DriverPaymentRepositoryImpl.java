package com.rider.paymentservice.driver.repository.jpa;

import com.rider.paymentservice.driver.model.DriverPayment;
import com.rider.paymentservice.driver.model.DriverSplitStatus;
import com.rider.paymentservice.driver.repository.DriverPaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link DriverPaymentRepository}. */
@Repository
@RequiredArgsConstructor
class DriverPaymentRepositoryImpl implements DriverPaymentRepository {

    private final JpaDriverPaymentRepository jpaRepository;

    @Override
    public DriverPayment save(DriverPayment payment) {
        return jpaRepository.save(payment);
    }

    @Override
    public List<DriverPayment> findByDriverIdOrderByCreatedAtDesc(String driverId) {
        return jpaRepository.findByDriverIdOrderByCreatedAtDesc(driverId);
    }

    @Override
    public Optional<DriverPayment> findByRideId(String rideId) {
        return jpaRepository.findByRideId(rideId);
    }

    @Override
    public List<DriverPayment> findByDriverIdAndRideId(String driverId, String rideId) {
        return jpaRepository.findByDriverIdAndRideId(driverId, rideId);
    }

    @Override
    public List<DriverPayment> findPendingSplit(LocalDateTime since, int limit) {
        return jpaRepository.findBySplitStatusAndCreatedAtAfterOrderByCreatedAtAsc(DriverSplitStatus.PENDING_SPLIT, since,
                PageRequest.of(0, limit));
    }

    @Override
    public long countByDriverIdAndCreatedAtBetween(String driverId, LocalDateTime start, LocalDateTime end) {
        return jpaRepository.countByDriverIdAndCreatedAtBetween(driverId, start, end);
    }
}
