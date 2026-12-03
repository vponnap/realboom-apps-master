package com.railcab.config.qa.adapter.out.jpa;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data repository behind {@link QaTestCaseJpaAdapter}; filtered lists go through {@link QaTestCaseSpecifications}. */
public interface QaTestCaseJpaRepository
        extends JpaRepository<QaTestCaseEntity, String>, JpaSpecificationExecutor<QaTestCaseEntity> {

    List<QaTestCaseEntity> findByWorkspaceAndEnvironmentAndTestKeyIn(String workspace, String environment,
                                                                     Collection<String> testKeys);

    List<QaTestCaseEntity> findByWorkspaceAndTestKeyIn(String workspace, Collection<String> testKeys);

    /** Module, sub-module and environment only; the page carries the row limit. */
    List<QaFacetView> findByWorkspace(String workspace, Pageable pageable);
}
