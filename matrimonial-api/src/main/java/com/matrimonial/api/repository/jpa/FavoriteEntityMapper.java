package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Favorite;
import org.springframework.stereotype.Component;

@Component
class FavoriteEntityMapper {

    FavoriteEntity toEntity(Favorite favorite) {
        if (favorite == null) return null;
        return FavoriteEntity.builder()
                .id(favorite.getId())
                .profileId(favorite.getProfileId())
                .favoritedProfileId(favorite.getFavoritedProfileId())
                .createdAt(favorite.getCreatedAt())
                .build();
    }

    Favorite toDomain(FavoriteEntity entity) {
        if (entity == null) return null;
        return Favorite.builder()
                .id(entity.getId())
                .profileId(entity.getProfileId())
                .favoritedProfileId(entity.getFavoritedProfileId())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
