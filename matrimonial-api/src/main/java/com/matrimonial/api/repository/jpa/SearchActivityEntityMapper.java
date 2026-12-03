package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.SearchActivity;
import org.springframework.stereotype.Component;

@Component
class SearchActivityEntityMapper {
    SearchActivityEntity toEntity(SearchActivity activity) {
        if (activity == null) {
            return null;
        }
        return SearchActivityEntity.builder().id(activity.getId()).profileId(activity.getProfileId())
                .searchedAt(activity.getSearchedAt()).build();
    }

    SearchActivity toDomain(SearchActivityEntity entity) {
        if (entity == null) {
            return null;
        }
        return SearchActivity.builder().id(entity.getId()).profileId(entity.getProfileId())
                .searchedAt(entity.getSearchedAt()).build();
    }
}
