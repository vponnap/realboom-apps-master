package com.railcab.config.qa.adapter.out.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data repository behind {@link QaRunJpaAdapter}; filtered lists go through {@link QaRunSpecifications}. */
public interface QaRunJpaRepository extends JpaRepository<QaRunEntity, String>, JpaSpecificationExecutor<QaRunEntity> {

    Optional<QaRunSummaryRow> findByEnvironmentAndJenkinsJobAndJenkinsBuildNumberAndWorkspace(String environment,
                                                                                               String jenkinsJob,
                                                                                               int jenkinsBuildNumber,
                                                                                               String workspace);

    Optional<QaRunSummaryRow> findFirstByEnvironmentAndJenkinsJobAndJenkinsBuildNumberOrderByStartedAtDesc(
            String environment, String jenkinsJob, int jenkinsBuildNumber);
}
