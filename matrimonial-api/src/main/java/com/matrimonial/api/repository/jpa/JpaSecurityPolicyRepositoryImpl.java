package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.SecurityPolicy;
import com.matrimonial.api.repository.SecurityPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaSecurityPolicyRepositoryImpl implements SecurityPolicyRepository {

    private final SpringDataSecurityPolicyJpaRepository springDataSecurityPolicyJpaRepository;
    private final SecurityPolicyEntityMapper securityPolicyEntityMapper;

    @Override
    public SecurityPolicy save(SecurityPolicy policy) {
        var saved = springDataSecurityPolicyJpaRepository.save(securityPolicyEntityMapper.toEntity(policy));
        return securityPolicyEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<SecurityPolicy> findById(String id) {
        return springDataSecurityPolicyJpaRepository.findById(id).map(securityPolicyEntityMapper::toDomain);
    }
}
