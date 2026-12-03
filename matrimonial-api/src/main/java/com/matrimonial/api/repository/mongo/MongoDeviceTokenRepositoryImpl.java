package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DeviceToken;
import com.matrimonial.api.repository.DeviceTokenRepository;
import com.matrimonial.api.repository.mapper.DeviceTokenMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoDeviceTokenRepositoryImpl implements DeviceTokenRepository {

    private final SpringDataDeviceTokenMongoRepository springDataDeviceTokenMongoRepository;
    private final DeviceTokenMapper deviceTokenMapper;

    @Override
    public DeviceToken save(DeviceToken deviceToken) {
        var saved = springDataDeviceTokenMongoRepository.save(deviceTokenMapper.toDocument(deviceToken));
        return deviceTokenMapper.toDomain(saved);
    }

    @Override
    public List<DeviceToken> findByUserId(String userId) {
        return springDataDeviceTokenMongoRepository.findByUserId(userId).stream()
                .map(deviceTokenMapper::toDomain)
                .toList();
    }

    @Override
    public Optional<DeviceToken> findByUserIdAndToken(String userId, String token) {
        return springDataDeviceTokenMongoRepository.findByUserIdAndToken(userId, token).map(deviceTokenMapper::toDomain);
    }

    @Override
    public void deleteByUserIdAndToken(String userId, String token) {
        springDataDeviceTokenMongoRepository.deleteByUserIdAndToken(userId, token);
    }
}
