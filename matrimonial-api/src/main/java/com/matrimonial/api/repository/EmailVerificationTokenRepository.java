package com.matrimonial.api.repository;

import com.matrimonial.api.domain.EmailVerificationToken;

import java.util.Optional;

public interface EmailVerificationTokenRepository {
    EmailVerificationToken save(EmailVerificationToken token);

    Optional<EmailVerificationToken> findByToken(String token);
}
