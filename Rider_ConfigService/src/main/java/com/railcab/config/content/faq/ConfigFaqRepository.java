package com.railcab.config.content.faq;

import java.util.List;
import java.util.Optional;

import com.railcab.config.common.PageResult;

/** Persistence port for {@link ConfigFaq}. */
public interface ConfigFaqRepository {

    ConfigFaq save(ConfigFaq faq);

    Optional<ConfigFaq> findById(Long id);

    void deleteById(Long id);

    /** Admin list, ordered by display order then id. */
    PageResult<ConfigFaq> search(FaqFilter filter, int page, int size);

    /**
     * Active FAQs for an app: audience ALL or the given one (null = ALL only), exactly the given language, all
     * cities or the given city (null city = all-city FAQs only). Ordered by display order then id.
     */
    List<ConfigFaq> findVisible(String audience, String cityCode, String language);
}
