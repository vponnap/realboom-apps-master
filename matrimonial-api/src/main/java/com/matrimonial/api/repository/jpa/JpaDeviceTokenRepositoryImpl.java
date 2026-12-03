package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DeviceToken;
import com.matrimonial.api.repository.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaDeviceTokenRepositoryImpl implements DeviceTokenRepository {

    private final SpringDataDeviceTokenJpaRepository springDataDeviceTokenJpaRepository;
    private final DeviceTokenEntityMapper deviceTokenEntityMapper;

    @Override
    public DeviceToken save(DeviceToken deviceToken) {
        var saved = springDataDeviceTokenJpaRepository.save(deviceTokenEntityMapper.toEntity(deviceToken));
        return deviceTokenEntityMapper.toDomain(saved);
    }

    @Override
    public List<DeviceToken> findByUserId(String userId) {
        return springDataDeviceTokenJpaRepository.findByUserId(userId).stream()
                .map(deviceTokenEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Optional<DeviceToken> findByUserIdAndToken(String userId, String token) {
        return springDataDeviceTokenJpaRepository.findByUserIdAndToken(userId, token).map(deviceTokenEntityMapper::toDomain);
    }

    @Override
    public void deleteByUserIdAndToken(String userId, String token) {
        springDataDeviceTokenJpaRepository.deleteByUserIdAndToken(userId, token);
    }
}
