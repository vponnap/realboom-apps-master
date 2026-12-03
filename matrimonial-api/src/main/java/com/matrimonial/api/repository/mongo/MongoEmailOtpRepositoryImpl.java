package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.EmailOtp;
import com.matrimonial.api.repository.EmailOtpRepository;
import com.matrimonial.api.repository.mapper.EmailOtpMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoEmailOtpRepositoryImpl implements EmailOtpRepository {

    private final SpringDataEmailOtpMongoRepository springDataEmailOtpMongoRepository;
    private final EmailOtpMapper emailOtpMapper;

    @Override
    public EmailOtp save(EmailOtp emailOtp) {
        var saved = springDataEmailOtpMongoRepository.save(emailOtpMapper.toDocument(emailOtp));
        return emailOtpMapper.toDomain(saved);
    }

    @Override
    public Optional<EmailOtp> findByUserId(String userId) {
        return springDataEmailOtpMongoRepository.findByUserId(userId).map(emailOtpMapper::toDomain);
    }
}
