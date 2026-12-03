package com.matrimonial.api.repository.jpa;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataFranchiseBiodataJpaRepository extends JpaRepository<FranchiseBiodataEntity, String> {
    Optional<FranchiseBiodataEntity> findByProfileId(String profileId);
}
