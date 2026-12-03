package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.FavoriteDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataFavoriteMongoRepository extends MongoRepository<FavoriteDocument, String> {
    boolean existsByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId);
    List<FavoriteDocument> findByProfileId(String profileId);
    void deleteByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId);

    long countByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(String profileId, java.time.Instant from, java.time.Instant to);
}
