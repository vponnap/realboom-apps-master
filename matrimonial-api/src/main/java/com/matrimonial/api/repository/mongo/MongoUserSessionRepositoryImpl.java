package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.UserSession;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.repository.mapper.UserSessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoUserSessionRepositoryImpl implements UserSessionRepository {

    private final SpringDataUserSessionMongoRepository springDataUserSessionMongoRepository;
    private final UserSessionMapper userSessionMapper;

    @Override
    public UserSession save(UserSession userSession) {
        var saved = springDataUserSessionMongoRepository.save(userSessionMapper.toDocument(userSession));
        return userSessionMapper.toDomain(saved);
    }

    @Override
    public Optional<UserSession> findById(String id) {
        return springDataUserSessionMongoRepository.findById(id).map(userSessionMapper::toDomain);
    }

    @Override
    public Optional<UserSession> findByRefreshTokenHash(String refreshTokenHash) {
        return springDataUserSessionMongoRepository.findByRefreshTokenHash(refreshTokenHash)
                .map(userSessionMapper::toDomain);
    }

    @Override
    public List<UserSession> findByUserIdOrderByCreatedAtDesc(String userId) {
        return springDataUserSessionMongoRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(userSessionMapper::toDomain)
                .toList();
    }
}
