package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Favorite;
import com.matrimonial.api.repository.FavoriteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaFavoriteRepositoryImpl implements FavoriteRepository {

    private final SpringDataFavoriteJpaRepository springDataFavoriteJpaRepository;
    private final FavoriteEntityMapper favoriteEntityMapper;

    @Override
    public Favorite save(Favorite favorite) {
        var saved = springDataFavoriteJpaRepository.save(favoriteEntityMapper.toEntity(favorite));
        return favoriteEntityMapper.toDomain(saved);
    }

    @Override
    public boolean existsByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId) {
        return springDataFavoriteJpaRepository.existsByProfileIdAndFavoritedProfileId(profileId, favoritedProfileId);
    }

    @Override
    public List<Favorite> findByProfileId(String profileId) {
        return springDataFavoriteJpaRepository.findByProfileId(profileId).stream()
                .map(favoriteEntityMapper::toDomain)
                .toList();
    }

    @Override
    public void deleteByProfileIdAndFavoritedProfileId(String profileId, String favoritedProfileId) {
        springDataFavoriteJpaRepository.deleteByProfileIdAndFavoritedProfileId(profileId, favoritedProfileId);
    }

    @Override
    public long count() {
        return springDataFavoriteJpaRepository.count();
    }

    @Override
    public long countSavedByProfileBetween(String profileId, java.time.Instant from, java.time.Instant to) {
        return springDataFavoriteJpaRepository.countByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(profileId, from, to);
    }
}
