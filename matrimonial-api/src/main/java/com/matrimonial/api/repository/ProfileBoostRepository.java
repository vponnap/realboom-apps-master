package com.matrimonial.api.repository;

import com.matrimonial.api.domain.ProfileBoost;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProfileBoostRepository {
    ProfileBoost save(ProfileBoost profileBoost);

    Optional<ProfileBoost> findByProfileId(String profileId);

    List<ProfileBoost> findByProfileIdIn(Collection<String> profileIds);
}
