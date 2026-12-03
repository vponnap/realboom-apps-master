package com.railcab.config.qa.adapter.out.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data repository behind {@link QaEndpointJpaAdapter}; filtered lists go through {@link QaEndpointSpecifications}. */
public interface QaEndpointJpaRepository
        extends JpaRepository<QaEndpointEntity, String>, JpaSpecificationExecutor<QaEndpointEntity> {
}
