package com.matrimonial.api.repository;

import com.matrimonial.api.domain.SearchActivity;

import java.time.Instant;

public interface SearchActivityRepository {
    SearchActivity save(SearchActivity activity);

    /** Premium-filter searches the member ran in [from, to). */
    long countByProfileBetween(String profileId, Instant from, Instant to);
}
