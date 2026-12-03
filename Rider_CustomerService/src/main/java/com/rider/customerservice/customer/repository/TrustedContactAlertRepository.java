package com.rider.customerservice.customer.repository;

/**
 * Database-agnostic persistence port for trusted-contact alerts. Implementations (e.g.
 * {@code jpa.TrustedContactAlertRepositoryImpl}) own the storage-specific details, so
 * callers can swap the backing store without touching the service layer.
 */
public interface TrustedContactAlertRepository {

    void deleteByCustomerId(String customerId);
}
