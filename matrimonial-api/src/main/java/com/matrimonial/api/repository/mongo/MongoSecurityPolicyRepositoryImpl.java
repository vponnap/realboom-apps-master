package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.SecurityPolicy;
import com.matrimonial.api.repository.SecurityPolicyRepository;
import com.matrimonial.api.repository.mapper.SecurityPolicyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoSecurityPolicyRepositoryImpl implements SecurityPolicyRepository {

    private final SpringDataSecurityPolicyMongoRepository springDataSecurityPolicyMongoRepository;
    private final SecurityPolicyMapper securityPolicyMapper;

    @Override
    public SecurityPolicy save(SecurityPolicy policy) {
        var saved = springDataSecurityPolicyMongoRepository.save(securityPolicyMapper.toDocument(policy));
        return securityPolicyMapper.toDomain(saved);
    }

    @Override
    public Optional<SecurityPolicy> findById(String id) {
        return springDataSecurityPolicyMongoRepository.findById(id).map(securityPolicyMapper::toDomain);
    }
}
