package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.EmailVerificationToken;
import com.matrimonial.api.repository.EmailVerificationTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaEmailVerificationTokenRepositoryImpl implements EmailVerificationTokenRepository {

    private final SpringDataEmailVerificationTokenJpaRepository springDataRepository;
    private final EmailVerificationTokenEntityMapper mapper;

    @Override
    public EmailVerificationToken save(EmailVerificationToken token) {
        var saved = springDataRepository.save(mapper.toEntity(token));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<EmailVerificationToken> findByToken(String token) {
        return springDataRepository.findByToken(token).map(mapper::toDomain);
    }
}
