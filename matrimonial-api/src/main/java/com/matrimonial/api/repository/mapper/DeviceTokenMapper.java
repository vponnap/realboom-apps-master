package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.DeviceToken;
import com.matrimonial.api.repository.document.DeviceTokenDocument;
import org.springframework.stereotype.Component;

@Component
public class DeviceTokenMapper {

    public DeviceTokenDocument toDocument(DeviceToken deviceToken) {
        if (deviceToken == null) return null;
        return DeviceTokenDocument.builder()
                .id(deviceToken.getId())
                .userId(deviceToken.getUserId())
                .platform(deviceToken.getPlatform())
                .token(deviceToken.getToken())
                .registeredAt(deviceToken.getRegisteredAt())
                .build();
    }

    public DeviceToken toDomain(DeviceTokenDocument document) {
        if (document == null) return null;
        return DeviceToken.builder()
                .id(document.getId())
                .userId(document.getUserId())
                .platform(document.getPlatform())
                .token(document.getToken())
                .registeredAt(document.getRegisteredAt())
                .build();
    }
}
