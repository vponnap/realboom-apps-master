package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.PlatformConfigOption;
import com.matrimonial.api.repository.document.PlatformConfigOptionDocument;
import org.springframework.stereotype.Component;

@Component
public class PlatformConfigOptionMapper {

    public PlatformConfigOptionDocument toDocument(PlatformConfigOption option) {
        if (option == null) return null;
        return PlatformConfigOptionDocument.builder()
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

    public PlatformConfigOption toDomain(PlatformConfigOptionDocument document) {
        if (document == null) return null;
        return PlatformConfigOption.builder()
                .id(document.getId())
                .category(document.getCategory())
                .value(document.getValue())
                .parentValue(document.getParentValue())
                .active(document.isActive())
                .displayOrder(document.getDisplayOrder())
                .createdAt(document.getCreatedAt())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
