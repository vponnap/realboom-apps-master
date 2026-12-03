package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.PhotoHash;
import com.matrimonial.api.repository.document.PhotoHashDocument;
import org.springframework.stereotype.Component;

@Component
public class PhotoHashMapper {

    public PhotoHashDocument toDocument(PhotoHash d) {
        if (d == null) return null;
        return PhotoHashDocument.builder()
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

    public PhotoHash toDomain(PhotoHashDocument d) {
        if (d == null) return null;
        return PhotoHash.builder()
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
}
