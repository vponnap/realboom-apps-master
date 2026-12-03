package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.PhoneOtp;
import com.matrimonial.api.repository.document.PhoneOtpDocument;
import org.springframework.stereotype.Component;

@Component
public class PhoneOtpMapper {

    public PhoneOtpDocument toDocument(PhoneOtp phoneOtp) {
        if (phoneOtp == null) {
            return null;
        }
        return PhoneOtpDocument.builder()
                .id(phoneOtp.getId())
                .userId(phoneOtp.getUserId())
                .phoneNumber(phoneOtp.getPhoneNumber())
                .code(phoneOtp.getCode())
                .expiresAt(phoneOtp.getExpiresAt())
                .used(phoneOtp.isUsed())
                .createdAt(phoneOtp.getCreatedAt())
                .build();
    }

    public PhoneOtp toDomain(PhoneOtpDocument document) {
        if (document == null) {
            return null;
        }
        return PhoneOtp.builder()
                .id(document.getId())
                .userId(document.getUserId())
                .phoneNumber(document.getPhoneNumber())
                .code(document.getCode())
                .expiresAt(document.getExpiresAt())
                .used(document.isUsed())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
