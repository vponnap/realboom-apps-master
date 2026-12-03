package com.railcab.config.content.banner;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.railcab.config.common.PageResult;

/** Persistence port for {@link ConfigBanner}. */
public interface ConfigBannerRepository {

    ConfigBanner save(ConfigBanner banner);

    Optional<ConfigBanner> findById(Long id);

    void deleteById(Long id);

    /** Admin list, ordered by display order then id. */
    PageResult<ConfigBanner> search(BannerFilter filter, int page, int size);

    /**
     * Banners visible to an app right now: active, inside their date range, for audience ALL or the given one
     * (null audience = ALL only), for all cities or the given city (null city = all-city banners only) and for all
     * languages or the given one (null language = language-less banners only). Ordered by display order then id.
     */
    List<ConfigBanner> findVisible(String audience, String cityCode, String language, Instant now);
}
