package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.repository.ProfileImageMetadataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** JPA/Postgres adapter for {@link ProfileImageMetadataRepository}. */
@Repository
@RequiredArgsConstructor
class ProfileImageMetadataRepositoryImpl implements ProfileImageMetadataRepository {

    private final JpaProfileImageMetadataRepository jpaRepository;
}
