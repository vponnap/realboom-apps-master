package com.matrimonial.api.repository.jpa;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataFranchiseProposalEventJpaRepository extends JpaRepository<FranchiseProposalEventEntity, String> {
    List<FranchiseProposalEventEntity> findByProposalIdOrderByAtAsc(String proposalId);
}
