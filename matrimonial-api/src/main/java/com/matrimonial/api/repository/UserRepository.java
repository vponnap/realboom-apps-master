package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository {
    User save(User user);

    Optional<User> findById(String id);

    Optional<User> findByEmail(String email);

    /** Accounts holding this mobile number (E.164). Not unique: the same person may belong to several organizations. */
    List<User> findByPhoneNumber(String phoneNumber);

    Optional<User> findByGoogleId(String googleId);

    boolean existsByEmail(String email);

    boolean existsByRole(DomainEnums.Role role);

    List<User> findByRole(DomainEnums.Role role);

    long count();

    /** Accounts with no organization yet, at most {@code limit}. */
    List<User> findWithoutTenant(int limit);

    List<User> findByAccountStatus(DomainEnums.AccountStatus accountStatus);

    long countByAccountStatus(DomainEnums.AccountStatus accountStatus);

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<User> findCreatedBetween(Instant from, Instant to);
}
