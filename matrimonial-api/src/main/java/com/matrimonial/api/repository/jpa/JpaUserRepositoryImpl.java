package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaUserRepositoryImpl implements UserRepository {

    private final SpringDataUserJpaRepository springDataUserJpaRepository;
    private final UserEntityMapper userEntityMapper;

    @Override
    public User save(User user) {
        var saved = springDataUserJpaRepository.save(userEntityMapper.toEntity(user));
        return userEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<User> findById(String id) {
        return springDataUserJpaRepository.findById(id).map(userEntityMapper::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return springDataUserJpaRepository.findByEmail(email).map(userEntityMapper::toDomain);
    }

    @Override
    public List<User> findByPhoneNumber(String phoneNumber) {
        return springDataUserJpaRepository.findByPhoneNumber(phoneNumber).stream().map(userEntityMapper::toDomain).toList();
    }

    @Override
    public Optional<User> findByGoogleId(String googleId) {
        return springDataUserJpaRepository.findByGoogleId(googleId).map(userEntityMapper::toDomain);
    }

    @Override
    public boolean existsByEmail(String email) {
        return springDataUserJpaRepository.existsByEmail(email);
    }

    @Override
    public boolean existsByRole(DomainEnums.Role role) {
        return springDataUserJpaRepository.existsByRolesContaining(role);
    }

    @Override
    public List<User> findWithoutTenant(int limit) {
        return springDataUserJpaRepository.findByTenantIdIsNull(org.springframework.data.domain.PageRequest.of(0, limit)).stream()
                .map(userEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<User> findByRole(DomainEnums.Role role) {
        return springDataUserJpaRepository.findByRolesContaining(role).stream()
                .map(userEntityMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataUserJpaRepository.count();
    }

    @Override
    public List<User> findByAccountStatus(DomainEnums.AccountStatus accountStatus) {
        return springDataUserJpaRepository.findByAccountStatus(accountStatus).stream()
                .map(userEntityMapper::toDomain)
                .toList();
    }

    @Override
    public long countByAccountStatus(DomainEnums.AccountStatus accountStatus) {
        return springDataUserJpaRepository.countByAccountStatus(accountStatus);
    }

    @Override
    public List<User> findCreatedBetween(Instant from, Instant to) {
        return springDataUserJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(userEntityMapper::toDomain)
                .toList();
    }
}
