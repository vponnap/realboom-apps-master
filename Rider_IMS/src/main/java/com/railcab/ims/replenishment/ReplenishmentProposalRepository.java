package com.railcab.ims.replenishment;

import java.util.Optional;

public interface ReplenishmentProposalRepository {
    ReplenishmentProposal save(ReplenishmentProposal proposal);

    Optional<ReplenishmentProposal> findById(String id);
}
