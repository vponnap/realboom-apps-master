package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Favorite;

import java.util.List;

public interface FavoriteRepository {
    Favorite save(Favorite favorite);
    boolean existsByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId);
    List<Favorite> findByProfileId(String profileId);
    void deleteByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId);
    long count();

    /** Profiles the member saved in [from, to) and still has saved: the plan-usage figure (removing a favourite deletes its row). */
    long countSavedByProfileBetween(String profileId, java.time.Instant from, java.time.Instant to);
}
