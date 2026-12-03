package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.EmailVerificationToken;
import com.matrimonial.api.repository.EmailVerificationTokenRepository;
import com.matrimonial.api.repository.mapper.EmailVerificationTokenMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoEmailVerificationTokenRepositoryImpl implements EmailVerificationTokenRepository {

    private final SpringDataEmailVerificationTokenMongoRepository springDataRepository;
    private final EmailVerificationTokenMapper mapper;

    @Override
    public EmailVerificationToken save(EmailVerificationToken token) {
        var saved = springDataRepository.save(mapper.toDocument(token));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<EmailVerificationToken> findByToken(String token) {
        return springDataRepository.findByToken(token).map(mapper::toDomain);
    }
}
