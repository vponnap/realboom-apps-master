package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoUserRepositoryImpl implements UserRepository {

    private final SpringDataUserMongoRepository springDataUserMongoRepository;
    private final UserMapper userMapper;

    @Override
    public User save(User user) {
        var saved = springDataUserMongoRepository.save(userMapper.toDocument(user));
        return userMapper.toDomain(saved);
    }

    @Override
    public Optional<User> findById(String id) {
        return springDataUserMongoRepository.findById(id).map(userMapper::toDomain);
    }

    @Override
    public List<User> findWithoutTenant(int limit) {
        return springDataUserMongoRepository.findByTenantIdIsNull(org.springframework.data.domain.PageRequest.of(0, limit)).stream()
                .map(userMapper::toDomain)
                .toList();
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return springDataUserMongoRepository.findByEmail(email).map(userMapper::toDomain);
    }

    @Override
    public List<User> findByPhoneNumber(String phoneNumber) {
        return springDataUserMongoRepository.findByPhoneNumber(phoneNumber).stream().map(userMapper::toDomain).toList();
    }

    @Override
    public Optional<User> findByGoogleId(String googleId) {
        return springDataUserMongoRepository.findByGoogleId(googleId).map(userMapper::toDomain);
    }

    @Override
    public boolean existsByEmail(String email) {
        return springDataUserMongoRepository.existsByEmail(email);
    }

    @Override
    public boolean existsByRole(DomainEnums.Role role) {
        return springDataUserMongoRepository.existsByRolesContaining(role);
    }

    @Override
    public List<User> findByRole(DomainEnums.Role role) {
        return springDataUserMongoRepository.findByRolesContaining(role).stream()
                .map(userMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataUserMongoRepository.count();
    }

    @Override
    public List<User> findByAccountStatus(DomainEnums.AccountStatus accountStatus) {
        return springDataUserMongoRepository.findByAccountStatus(accountStatus).stream()
                .map(userMapper::toDomain)
                .toList();
    }

    @Override
    public long countByAccountStatus(DomainEnums.AccountStatus accountStatus) {
        return springDataUserMongoRepository.countByAccountStatus(accountStatus);
    }

    @Override
    public List<User> findCreatedBetween(Instant from, Instant to) {
        return springDataUserMongoRepository.findCreatedBetween(from, to).stream()
                .map(userMapper::toDomain)
                .toList();
    }
}
