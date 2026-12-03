package com.railcab.config.content.banner;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data repository behind {@link ConfigBannerJpaAdapter}. */
public interface ConfigBannerJpaRepository extends JpaRepository<ConfigBanner, Long>, JpaSpecificationExecutor<ConfigBanner> {
}
