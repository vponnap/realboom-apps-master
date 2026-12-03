package com.rider.paymentservice.driver.repository.jpa;

import com.rider.paymentservice.driver.model.DriverPayment;
import com.rider.paymentservice.driver.model.DriverSplitStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code driver_payments}. Not injected directly — see {@link DriverPaymentRepositoryImpl}. */
interface JpaDriverPaymentRepository extends JpaRepository<DriverPayment, String> {

    List<DriverPayment> findByDriverIdOrderByCreatedAtDesc(String driverId);

    Optional<DriverPayment> findByRideId(String rideId);

    List<DriverPayment> findByDriverIdAndRideId(String driverId, String rideId);

    List<DriverPayment> findBySplitStatusAndCreatedAtAfterOrderByCreatedAtAsc(DriverSplitStatus status, LocalDateTime since,
                                                                               Pageable page);

    long countByDriverIdAndCreatedAtBetween(String driverId, LocalDateTime start, LocalDateTime end);
}
