package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.PhoneOtp;
import com.matrimonial.api.repository.PhoneOtpRepository;
import com.matrimonial.api.repository.mapper.PhoneOtpMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoPhoneOtpRepositoryImpl implements PhoneOtpRepository {

    private final SpringDataPhoneOtpMongoRepository springDataPhoneOtpMongoRepository;
    private final PhoneOtpMapper phoneOtpMapper;

    @Override
    public PhoneOtp save(PhoneOtp phoneOtp) {
        var saved = springDataPhoneOtpMongoRepository.save(phoneOtpMapper.toDocument(phoneOtp));
        return phoneOtpMapper.toDomain(saved);
    }

    @Override
    public Optional<PhoneOtp> findByUserId(String userId) {
        return springDataPhoneOtpMongoRepository.findByUserId(userId).map(phoneOtpMapper::toDomain);
    }
}
