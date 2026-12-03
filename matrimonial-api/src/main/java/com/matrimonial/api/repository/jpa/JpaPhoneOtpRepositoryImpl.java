package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.PhoneOtp;
import com.matrimonial.api.repository.PhoneOtpRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaPhoneOtpRepositoryImpl implements PhoneOtpRepository {

    private final SpringDataPhoneOtpJpaRepository springDataPhoneOtpJpaRepository;
    private final PhoneOtpEntityMapper phoneOtpEntityMapper;

    @Override
    public PhoneOtp save(PhoneOtp phoneOtp) {
        var saved = springDataPhoneOtpJpaRepository.save(phoneOtpEntityMapper.toEntity(phoneOtp));
        return phoneOtpEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<PhoneOtp> findByUserId(String userId) {
        return springDataPhoneOtpJpaRepository.findByUserId(userId).map(phoneOtpEntityMapper::toDomain);
    }
}
