package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Preference;

import java.util.Optional;

public interface PreferenceRepository {
    Preference save(Preference preference);

    Optional<Preference> findByProfileId(String profileId);
}
