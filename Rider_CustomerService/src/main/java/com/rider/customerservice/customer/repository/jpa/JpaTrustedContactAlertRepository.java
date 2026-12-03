package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.entity.TrustedContactAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA binding for {@code trusted_contact_alerts}. Not injected directly — see {@link TrustedContactAlertRepositoryImpl}. */
interface JpaTrustedContactAlertRepository extends JpaRepository<TrustedContactAlertEntity, String> {

    void deleteByCustomerId(String customerId);
}
