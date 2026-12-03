package com.matrimonial.api.repository;

import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.domain.CustomerConsent;

import java.util.List;
import java.util.Optional;

/** Port for customers' consent records. */
public interface CustomerConsentRepository {
    CustomerConsent save(CustomerConsent consent);

    List<CustomerConsent> findByCustomerUserId(String customerUserId);

    Optional<CustomerConsent> findByCustomerUserIdAndPurpose(String customerUserId, ConsentPurpose purpose);
}
