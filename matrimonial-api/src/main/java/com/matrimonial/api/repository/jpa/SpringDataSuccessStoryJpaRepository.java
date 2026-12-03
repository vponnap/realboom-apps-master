package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataSuccessStoryJpaRepository extends JpaRepository<SuccessStoryEntity, String> {
    List<SuccessStoryEntity> findByStatus(DomainEnums.ReviewStatus status);
    Page<SuccessStoryEntity> findByStatus(DomainEnums.ReviewStatus status, Pageable pageable);
    List<SuccessStoryEntity> findBySubmitterProfileId(String submitterProfileId);

    java.util.Optional<SuccessStoryEntity> findByProposalId(String proposalId);
}
