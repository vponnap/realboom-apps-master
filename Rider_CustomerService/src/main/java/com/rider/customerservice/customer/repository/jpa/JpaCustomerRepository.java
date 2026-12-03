package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Spring Data JPA binding for {@code customers}. Not injected directly — see {@link CustomerRepositoryImpl}. */
interface JpaCustomerRepository extends JpaRepository<CustomerEntity, String>, JpaSpecificationExecutor<CustomerEntity> {

    boolean existsByPhoneNumberAndTenantId(String phoneNumber, String tenantId);

    boolean existsByPhoneNumberAndTenantIdIsNull(String phoneNumber);

    @Query("select c from CustomerEntity c where c.welcomeCreditsGrantedAt is null order by c.createdAt asc, c.id asc")
    List<CustomerEntity> findAwaitingWelcomeCredits(Pageable pageable);

    @Transactional
    @Modifying
    @Query("update CustomerEntity c set c.welcomeCreditsGrantedAt = :grantedAt where c.id = :id")
    int markWelcomeCreditsGranted(@Param("id") String id, @Param("grantedAt") LocalDateTime grantedAt);

    /** Every query below shares the tenant condition: unrestricted, or an unowned row, or the caller's organization. */
    @Query("select count(c) from CustomerEntity c where (c.status = :status"
            + " or (:includeNull = true and c.status is null))"
            + " and (:unrestricted = true or c.tenantId is null or c.tenantId = :tenantId)")
    long countByStatusIncludingNull(@Param("status") AccountStatus status,
                                    @Param("includeNull") boolean includeNull,
                                    @Param("unrestricted") boolean unrestricted,
                                    @Param("tenantId") String tenantId);

    @Query("select count(c) from CustomerEntity c where c.createdAt < :before"
            + " and (:unrestricted = true or c.tenantId is null or c.tenantId = :tenantId)")
    long countCreatedBefore(@Param("before") LocalDateTime before,
                            @Param("unrestricted") boolean unrestricted,
                            @Param("tenantId") String tenantId);

    /** Rows of [year (Integer), month (Integer), count (Long)]. */
    @Query("select extract(year from c.createdAt), extract(month from c.createdAt), count(c)"
            + " from CustomerEntity c where c.createdAt >= :from"
            + " and (:unrestricted = true or c.tenantId is null or c.tenantId = :tenantId)"
            + " group by extract(year from c.createdAt), extract(month from c.createdAt)")
    List<Object[]> countCreatedPerMonthSince(@Param("from") LocalDateTime from,
                                             @Param("unrestricted") boolean unrestricted,
                                             @Param("tenantId") String tenantId);
}
