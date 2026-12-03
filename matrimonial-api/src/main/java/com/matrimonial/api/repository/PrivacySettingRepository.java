package com.matrimonial.api.repository;

import com.matrimonial.api.domain.PrivacySetting;

import java.util.Optional;

public interface PrivacySettingRepository {
    PrivacySetting save(PrivacySetting privacySetting);

    Optional<PrivacySetting> findByProfileId(String profileId);
}
