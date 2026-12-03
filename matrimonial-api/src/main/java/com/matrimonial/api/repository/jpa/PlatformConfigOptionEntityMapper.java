package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.PlatformConfigOption;
import org.springframework.stereotype.Component;

@Component
class PlatformConfigOptionEntityMapper {

    PlatformConfigOptionEntity toEntity(PlatformConfigOption option) {
        if (option == null) return null;
        return PlatformConfigOptionEntity.builder()
                .id(option.getId())
                .category(option.getCategory())
                .value(option.getValue())
                .parentValue(option.getParentValue())
                .active(option.isActive())
                .displayOrder(option.getDisplayOrder())
                .createdAt(option.getCreatedAt())
                .updatedAt(option.getUpdatedAt())
                .build();
    }

    PlatformConfigOption toDomain(PlatformConfigOptionEntity entity) {
        if (entity == null) return null;
        return PlatformConfigOption.builder()
                .id(entity.getId())
                .category(entity.getCategory())
                .value(entity.getValue())
                .parentValue(entity.getParentValue())
                .active(entity.isActive())
                .displayOrder(entity.getDisplayOrder())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
