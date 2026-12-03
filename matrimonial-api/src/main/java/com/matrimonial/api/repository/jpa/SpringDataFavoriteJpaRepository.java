package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataFavoriteJpaRepository extends JpaRepository<FavoriteEntity, String> {
    boolean existsByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId);
    List<FavoriteEntity> findByProfileId(String profileId);
    void deleteByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId);

    long countByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(String profileId, java.time.Instant from, java.time.Instant to);
}
