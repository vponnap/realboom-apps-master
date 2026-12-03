package com.matrimonial.api.repository;

import com.matrimonial.api.domain.SecurityPolicy;

import java.util.Optional;

public interface SecurityPolicyRepository {
    SecurityPolicy save(SecurityPolicy policy);

    Optional<SecurityPolicy> findById(String id);
}
