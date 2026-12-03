package com.rider.customerservice.customer.repository;

/**
 * Database-agnostic persistence port for profile image metadata. Implementations (e.g.
 * {@code jpa.ProfileImageMetadataRepositoryImpl}) own the storage-specific details, so
 * callers can swap the backing store without touching the service layer.
 * <p>
 * Not currently wired into any service (see {@code CustomerService#uploadProfileImage}
 * javadoc for why this table is deliberately left unpopulated) — kept for schema
 * completeness.
 */
public interface ProfileImageMetadataRepository {
}
