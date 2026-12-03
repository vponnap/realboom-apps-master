package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DeviceToken;
import org.springframework.stereotype.Component;

@Component
class DeviceTokenEntityMapper {

    DeviceTokenEntity toEntity(DeviceToken deviceToken) {
        if (deviceToken == null) return null;
        return DeviceTokenEntity.builder()
                .id(deviceToken.getId())
                .userId(deviceToken.getUserId())
                .platform(deviceToken.getPlatform())
                .token(deviceToken.getToken())
                .registeredAt(deviceToken.getRegisteredAt())
                .build();
    }

    DeviceToken toDomain(DeviceTokenEntity entity) {
        if (entity == null) return null;
        return DeviceToken.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .platform(entity.getPlatform())
                .token(entity.getToken())
                .registeredAt(entity.getRegisteredAt())
                .build();
    }
}
