package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataDeviceTokenJpaRepository extends JpaRepository<DeviceTokenEntity, String> {
    List<DeviceTokenEntity> findByUserId(String userId);
    Optional<DeviceTokenEntity> findByUserIdAndToken(String userId, String token);
    void deleteByUserIdAndToken(String userId, String token);
}
