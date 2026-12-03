package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.EmailOtp;
import com.matrimonial.api.repository.EmailOtpRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaEmailOtpRepositoryImpl implements EmailOtpRepository {

    private final SpringDataEmailOtpJpaRepository springDataEmailOtpJpaRepository;
    private final EmailOtpEntityMapper emailOtpEntityMapper;

    @Override
    public EmailOtp save(EmailOtp emailOtp) {
        var saved = springDataEmailOtpJpaRepository.save(emailOtpEntityMapper.toEntity(emailOtp));
        return emailOtpEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<EmailOtp> findByUserId(String userId) {
        return springDataEmailOtpJpaRepository.findByUserId(userId).map(emailOtpEntityMapper::toDomain);
    }
}
