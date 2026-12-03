package com.railcab.config.qa.adapter.out.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data repository behind {@link QaStudioCaseJpaAdapter}; filtered lists go through {@link QaStudioCaseSpecifications}. */
public interface QaStudioCaseJpaRepository
        extends JpaRepository<QaStudioCaseEntity, String>, JpaSpecificationExecutor<QaStudioCaseEntity> {
}
