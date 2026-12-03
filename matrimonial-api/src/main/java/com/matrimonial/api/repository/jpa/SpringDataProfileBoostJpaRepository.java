package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

interface SpringDataProfileBoostJpaRepository extends JpaRepository<ProfileBoostEntity, String> {
    Optional<ProfileBoostEntity> findByProfileId(String profileId);

    List<ProfileBoostEntity> findByProfileIdIn(Collection<String> profileIds);
}
