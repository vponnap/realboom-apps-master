package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.domain.CustomerConsent;
import com.matrimonial.api.repository.CustomerConsentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaCustomerConsentRepositoryImpl implements CustomerConsentRepository {

    private final SpringDataCustomerConsentJpaRepository repository;
    private final CustomerConsentEntityMapper mapper;

    @Override
    public CustomerConsent save(CustomerConsent consent) {
        return mapper.toDomain(repository.save(mapper.toEntity(consent)));
    }

    @Override
    public List<CustomerConsent> findByCustomerUserId(String customerUserId) {
        return repository.findByCustomerUserId(customerUserId).stream().map(mapper::toDomain).toList();
    }

    @Override
    public Optional<CustomerConsent> findByCustomerUserIdAndPurpose(String customerUserId, ConsentPurpose purpose) {
        return repository.findByCustomerUserIdAndPurpose(customerUserId, purpose).map(mapper::toDomain);
    }
}
