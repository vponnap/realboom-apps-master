package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.EmailVerificationToken;
import com.matrimonial.api.repository.document.EmailVerificationTokenDocument;
import org.springframework.stereotype.Component;

@Component
public class EmailVerificationTokenMapper {

    public EmailVerificationTokenDocument toDocument(EmailVerificationToken token) {
        if (token == null) {
            return null;
        }
        return EmailVerificationTokenDocument.builder()
                .id(token.getId())
                .userId(token.getUserId())
                .token(token.getToken())
                .expiresAt(token.getExpiresAt())
                .used(token.isUsed())
                .createdAt(token.getCreatedAt())
                .build();
    }

    public EmailVerificationToken toDomain(EmailVerificationTokenDocument document) {
        if (document == null) {
            return null;
        }
        return EmailVerificationToken.builder()
                .id(document.getId())
                .userId(document.getUserId())
                .token(document.getToken())
                .expiresAt(document.getExpiresAt())
                .used(document.isUsed())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
