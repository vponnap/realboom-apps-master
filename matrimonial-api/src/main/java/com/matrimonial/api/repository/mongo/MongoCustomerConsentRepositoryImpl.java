package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.domain.CustomerConsent;
import com.matrimonial.api.repository.CustomerConsentRepository;
import com.matrimonial.api.repository.mapper.CustomerConsentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoCustomerConsentRepositoryImpl implements CustomerConsentRepository {

    private final SpringDataCustomerConsentMongoRepository repository;
    private final CustomerConsentMapper mapper;

    @Override
    public CustomerConsent save(CustomerConsent consent) {
        return mapper.toDomain(repository.save(mapper.toDocument(consent)));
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
