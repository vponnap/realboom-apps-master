package com.matrimonial.api.repository;

import com.matrimonial.api.domain.franchise.FranchiseBiodata;

import java.util.Optional;

/** Port for the extra biodata of franchise customers. */
public interface FranchiseBiodataRepository {
    FranchiseBiodata save(FranchiseBiodata biodata);

    Optional<FranchiseBiodata> findByProfileId(String profileId);
}
