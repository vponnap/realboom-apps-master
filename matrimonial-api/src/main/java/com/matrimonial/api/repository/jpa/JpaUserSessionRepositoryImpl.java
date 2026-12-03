package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.UserSession;
import com.matrimonial.api.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaUserSessionRepositoryImpl implements UserSessionRepository {

    private final SpringDataUserSessionJpaRepository springDataUserSessionJpaRepository;
    private final UserSessionEntityMapper userSessionEntityMapper;

    @Override
    public UserSession save(UserSession userSession) {
        var saved = springDataUserSessionJpaRepository.save(userSessionEntityMapper.toEntity(userSession));
        return userSessionEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<UserSession> findById(String id) {
        return springDataUserSessionJpaRepository.findById(id).map(userSessionEntityMapper::toDomain);
    }

    @Override
    public Optional<UserSession> findByRefreshTokenHash(String refreshTokenHash) {
        return springDataUserSessionJpaRepository.findByRefreshTokenHash(refreshTokenHash)
                .map(userSessionEntityMapper::toDomain);
    }

    @Override
    public List<UserSession> findByUserIdOrderByCreatedAtDesc(String userId) {
        return springDataUserSessionJpaRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(userSessionEntityMapper::toDomain)
                .toList();
    }
}
