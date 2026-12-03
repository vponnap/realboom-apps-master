package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.EmailOtp;
import com.matrimonial.api.repository.document.EmailOtpDocument;
import org.springframework.stereotype.Component;

@Component
public class EmailOtpMapper {

    public EmailOtpDocument toDocument(EmailOtp emailOtp) {
        if (emailOtp == null) {
            return null;
        }
        return EmailOtpDocument.builder()
                .id(emailOtp.getId())
                .userId(emailOtp.getUserId())
                .code(emailOtp.getCode())
                .expiresAt(emailOtp.getExpiresAt())
                .used(emailOtp.isUsed())
                .createdAt(emailOtp.getCreatedAt())
                .build();
    }

    public EmailOtp toDomain(EmailOtpDocument document) {
        if (document == null) {
            return null;
        }
        return EmailOtp.builder()
                .id(document.getId())
                .userId(document.getUserId())
                .code(document.getCode())
                .expiresAt(document.getExpiresAt())
                .used(document.isUsed())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
