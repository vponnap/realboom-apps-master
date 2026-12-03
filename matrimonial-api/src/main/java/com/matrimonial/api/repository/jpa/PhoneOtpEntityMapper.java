package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.PhoneOtp;
import org.springframework.stereotype.Component;

@Component
class PhoneOtpEntityMapper {

    PhoneOtpEntity toEntity(PhoneOtp phoneOtp) {
        if (phoneOtp == null) {
            return null;
        }
        return PhoneOtpEntity.builder()
                .id(phoneOtp.getId())
                .userId(phoneOtp.getUserId())
                .phoneNumber(phoneOtp.getPhoneNumber())
                .code(phoneOtp.getCode())
                .expiresAt(phoneOtp.getExpiresAt())
                .used(phoneOtp.isUsed())
                .createdAt(phoneOtp.getCreatedAt())
                .build();
    }

    PhoneOtp toDomain(PhoneOtpEntity entity) {
        if (entity == null) {
            return null;
        }
        return PhoneOtp.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .phoneNumber(entity.getPhoneNumber())
                .code(entity.getCode())
                .expiresAt(entity.getExpiresAt())
                .used(entity.isUsed())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
