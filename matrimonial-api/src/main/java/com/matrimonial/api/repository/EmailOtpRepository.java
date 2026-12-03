package com.matrimonial.api.repository;

import com.matrimonial.api.domain.EmailOtp;

import java.util.Optional;

public interface EmailOtpRepository {
    EmailOtp save(EmailOtp emailOtp);

    Optional<EmailOtp> findByUserId(String userId);
}
