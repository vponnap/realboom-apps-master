package com.matrimonial.api.repository;

import com.matrimonial.api.domain.PhoneOtp;

import java.util.Optional;

public interface PhoneOtpRepository {
    PhoneOtp save(PhoneOtp phoneOtp);

    Optional<PhoneOtp> findByUserId(String userId);
}
