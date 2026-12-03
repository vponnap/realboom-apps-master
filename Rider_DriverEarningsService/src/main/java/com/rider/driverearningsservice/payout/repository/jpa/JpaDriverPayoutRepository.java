package com.rider.driverearningsservice.payout.repository.jpa;

import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

/** Spring Data JPA binding for {@code DriverPayoutEntity}. Not injected directly — see {@link DriverPayoutRepositoryImpl}. */
interface JpaDriverPayoutRepository extends JpaRepository<DriverPayoutEntity, String> {

    @Query("SELECT COUNT(p) > 0 FROM DriverPayoutEntity p WHERE p.driverId = :driverId AND p.status = :status "
            + "AND (:unrestricted = true OR p.tenantId IS NULL OR p.tenantId = :tenantId)")
    boolean existsByDriverIdAndStatus(@Param("driverId") String driverId, @Param("status") String status,
                                      @Param("unrestricted") boolean unrestricted, @Param("tenantId") String tenantId);

    List<DriverPayoutEntity> findTop50ByDriverIdOrderByRequestedAtDesc(String driverId);

    @Query("SELECT COALESCE(SUM(p.requestedAmount), 0) FROM DriverPayoutEntity p "
            + "WHERE p.driverId = :driverId AND p.status = 'COMPLETED' "
            + "AND (:unrestricted = true OR p.tenantId IS NULL OR p.tenantId = :tenantId)")
    BigDecimal sumCompletedAmountByDriverId(@Param("driverId") String driverId,
                                            @Param("unrestricted") boolean unrestricted,
                                            @Param("tenantId") String tenantId);

    /** The staff list: by status (all when null), newest first, the caller's organization only. */
    @Query("SELECT p FROM DriverPayoutEntity p WHERE (:status IS NULL OR p.status = :status) "
            + "AND (:unrestricted = true OR p.tenantId IS NULL OR p.tenantId = :tenantId) ORDER BY p.requestedAt DESC, p.id DESC")
    org.springframework.data.domain.Page<DriverPayoutEntity> findForStaff(@Param("status") String status,
                                                                         @Param("unrestricted") boolean unrestricted,
                                                                         @Param("tenantId") String tenantId,
                                                                         org.springframework.data.domain.Pageable page);

    /** Moves a payout out of {@code from} only, so two staff members can never both process it. */
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DriverPayoutEntity p SET p.status = :to, p.utrNumber = :utr, p.adminNotes = :note, p.processedAt = :at "
            + "WHERE p.id = :id AND p.status = :from")
    int process(@Param("id") String id, @Param("from") String from, @Param("to") String to, @Param("utr") String utr,
                @Param("note") String note, @Param("at") java.time.LocalDateTime at);
}
