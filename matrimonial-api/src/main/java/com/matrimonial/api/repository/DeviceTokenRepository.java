package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DeviceToken;

import java.util.List;
import java.util.Optional;

public interface DeviceTokenRepository {
    DeviceToken save(DeviceToken deviceToken);
    List<DeviceToken> findByUserId(String userId);
    Optional<DeviceToken> findByUserIdAndToken(String userId, String token);
    void deleteByUserIdAndToken(String userId, String token);
}
