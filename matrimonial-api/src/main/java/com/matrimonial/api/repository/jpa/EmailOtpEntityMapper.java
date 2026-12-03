package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.EmailOtp;
import org.springframework.stereotype.Component;

@Component
class EmailOtpEntityMapper {

    EmailOtpEntity toEntity(EmailOtp emailOtp) {
        if (emailOtp == null) {
            return null;
        }
        return EmailOtpEntity.builder()
                .id(emailOtp.getId())
                .userId(emailOtp.getUserId())
                .code(emailOtp.getCode())
                .expiresAt(emailOtp.getExpiresAt())
                .used(emailOtp.isUsed())
                .createdAt(emailOtp.getCreatedAt())
                .build();
    }

    EmailOtp toDomain(EmailOtpEntity entity) {
        if (entity == null) {
            return null;
        }
        return EmailOtp.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .code(entity.getCode())
                .expiresAt(entity.getExpiresAt())
                .used(entity.isUsed())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
