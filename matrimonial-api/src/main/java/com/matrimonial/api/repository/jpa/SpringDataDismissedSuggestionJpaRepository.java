package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataDismissedSuggestionJpaRepository extends JpaRepository<DismissedSuggestionEntity, String> {
    boolean existsByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId);

    List<DismissedSuggestionEntity> findByProfileId(String profileId);

    void deleteByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId);
}
