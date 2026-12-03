package com.railcab.config.content.appversion;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data repository behind {@link ConfigAppVersionJpaAdapter}. */
public interface ConfigAppVersionJpaRepository
        extends JpaRepository<ConfigAppVersion, Long>, JpaSpecificationExecutor<ConfigAppVersion> {

    List<ConfigAppVersion> findByAppAndPlatformAndActiveTrue(String app, String platform);
}
