package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Favorite;
import com.matrimonial.api.repository.document.FavoriteDocument;
import org.springframework.stereotype.Component;

@Component
public class FavoriteMapper {

    public FavoriteDocument toDocument(Favorite favorite) {
        if (favorite == null) return null;
        return FavoriteDocument.builder()
                .id(favorite.getId())
                .profileId(favorite.getProfileId())
                .favoritedProfileId(favorite.getFavoritedProfileId())
                .createdAt(favorite.getCreatedAt())
                .build();
    }

    public Favorite toDomain(FavoriteDocument document) {
        if (document == null) return null;
        return Favorite.builder()
                .id(document.getId())
                .profileId(document.getProfileId())
                .favoritedProfileId(document.getFavoritedProfileId())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
