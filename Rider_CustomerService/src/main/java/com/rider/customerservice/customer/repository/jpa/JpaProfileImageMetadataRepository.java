package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.entity.ProfileImageMetadataEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA binding for {@code profile_image_metadata}. Not injected directly — see {@link ProfileImageMetadataRepositoryImpl}. */
interface JpaProfileImageMetadataRepository extends JpaRepository<ProfileImageMetadataEntity, String> {
}
