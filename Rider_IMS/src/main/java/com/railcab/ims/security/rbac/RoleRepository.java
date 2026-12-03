package com.railcab.ims.security.rbac;

import java.util.List;
import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code RoleMongoRepositoryAdapter} or
 * {@code RoleJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface RoleRepository {
    Role save(Role role);

    Optional<Role> findById(String id);

    Optional<Role> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<Role> findAll();
}
