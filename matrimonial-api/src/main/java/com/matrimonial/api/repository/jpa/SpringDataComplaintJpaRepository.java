package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.matrimonial.api.domain.ComplaintStatus;

import java.util.List;

interface SpringDataComplaintJpaRepository extends JpaRepository<ComplaintEntity, String> {
    List<ComplaintEntity> findByCustomerUserId(String customerUserId, org.springframework.data.domain.Pageable pageable);

    List<ComplaintEntity> findByTenantIdAndStatusNot(String tenantId, ComplaintStatus status, org.springframework.data.domain.Pageable pageable);

    List<ComplaintEntity> findByTenantIdAndFranchiseIdInAndStatusNot(String tenantId, java.util.Collection<String> franchiseIds, ComplaintStatus status, org.springframework.data.domain.Pageable pageable);

    List<ComplaintEntity> findByStatusAndFranchiseDueAtBefore(ComplaintStatus status, java.time.Instant now, org.springframework.data.domain.Pageable pageable);

}
