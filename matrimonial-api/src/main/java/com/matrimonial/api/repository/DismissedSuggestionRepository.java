package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DismissedSuggestion;

import java.util.List;

public interface DismissedSuggestionRepository {
    DismissedSuggestion save(DismissedSuggestion dismissedSuggestion);

    boolean existsByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId);

    List<DismissedSuggestion> findByProfileId(String profileId);

    void deleteByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId);
}
