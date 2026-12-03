package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.SearchActivity;
import com.matrimonial.api.repository.document.SearchActivityDocument;
import org.springframework.stereotype.Component;

@Component
public class SearchActivityMapper {
    public SearchActivityDocument toDocument(SearchActivity activity) {
        if (activity == null) {
            return null;
        }
        return SearchActivityDocument.builder().id(activity.getId()).profileId(activity.getProfileId())
                .searchedAt(activity.getSearchedAt()).build();
    }

    public SearchActivity toDomain(SearchActivityDocument document) {
        if (document == null) {
            return null;
        }
        return SearchActivity.builder().id(document.getId()).profileId(document.getProfileId())
                .searchedAt(document.getSearchedAt()).build();
    }
}
