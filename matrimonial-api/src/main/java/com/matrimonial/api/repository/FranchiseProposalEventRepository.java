package com.matrimonial.api.repository;

import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;

import java.util.List;

/** Port for the append-only log of proposal steps. */
public interface FranchiseProposalEventRepository {
    FranchiseProposalEvent save(FranchiseProposalEvent event);

    List<FranchiseProposalEvent> findByProposalIdOrderByAtAsc(String proposalId);
}
