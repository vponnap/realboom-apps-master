package com.railcab.config.content.appversion;

import java.util.List;
import java.util.Optional;

import com.railcab.config.common.PageResult;

/** Persistence port for {@link ConfigAppVersion}. */
public interface ConfigAppVersionRepository {

    ConfigAppVersion save(ConfigAppVersion version);

    Optional<ConfigAppVersion> findById(Long id);

    void deleteById(Long id);

    /** Admin list, ordered by app, platform, id. */
    PageResult<ConfigAppVersion> search(AppVersionFilter filter, int page, int size);

    /**
     * Active rows of an app and platform (all cities) that the current caller may read (its organization's and the
     * shared ones); the caller picks the city-specific one.
     */
    List<ConfigAppVersion> findActive(String app, String platform);
}
