package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.PhotoHash;
import org.springframework.stereotype.Component;

@Component
class PhotoHashEntityMapper {

    PhotoHashEntity toEntity(PhotoHash d) {
        if (d == null) return null;
        return PhotoHashEntity.builder()
                .id(d.getId())
                .tenantId(d.getTenantId())
                .profileId(d.getProfileId())
                .photoId(d.getPhotoId())
                .hash(d.getHash())
                .band0(d.getBand0())
                .band1(d.getBand1())
                .band2(d.getBand2())
                .band3(d.getBand3())
                .createdAt(d.getCreatedAt())
                .build();
    }

    PhotoHash toDomain(PhotoHashEntity e) {
        if (e == null) return null;
        return PhotoHash.builder()
                .id(e.getId())
                .tenantId(e.getTenantId())
                .profileId(e.getProfileId())
                .photoId(e.getPhotoId())
                .hash(e.getHash())
                .band0(e.getBand0())
                .band1(e.getBand1())
                .band2(e.getBand2())
                .band3(e.getBand3())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
