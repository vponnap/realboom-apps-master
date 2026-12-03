package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.Favorite;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.mapper.FavoriteMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoFavoriteRepositoryImpl implements FavoriteRepository {

    private final SpringDataFavoriteMongoRepository springDataFavoriteMongoRepository;
    private final FavoriteMapper favoriteMapper;

    @Override
    public Favorite save(Favorite favorite) {
        var saved = springDataFavoriteMongoRepository.save(favoriteMapper.toDocument(favorite));
        return favoriteMapper.toDomain(saved);
    }

    @Override
    public boolean existsByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId) {
        return springDataFavoriteMongoRepository.existsByProfileIdAndFavoritedProfileId(profileId, favoritedProfileId);
    }

    @Override
    public List<Favorite> findByProfileId(String profileId) {
        return springDataFavoriteMongoRepository.findByProfileId(profileId).stream()
                .map(favoriteMapper::toDomain)
                .toList();
    }

    @Override
    public void deleteByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId) {
        springDataFavoriteMongoRepository.deleteByProfileIdAndFavoritedProfileId(profileId, favoritedProfileId);
    }

    @Override
    public long count() {
        return springDataFavoriteMongoRepository.count();
    }

    @Override
    public long countSavedByProfileBetween(String profileId, java.time.Instant from, java.time.Instant to) {
        return springDataFavoriteMongoRepository.countByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(profileId, from, to);
    }
}
