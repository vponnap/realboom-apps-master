package com.matrimonial.api.service.search;

import com.matrimonial.api.config.SearchProperties;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.repository.ProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** Publishes every existing profile to the search index once at startup when {@code app.search.reindex-on-start} is true. */
@Component
public class ProfileSearchReindexer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProfileSearchReindexer.class);

    private final SearchProperties properties;
    private final ProfileRepository profiles;
    private final ProfileIndexer indexer;

    public ProfileSearchReindexer(SearchProperties properties, ProfileRepository profiles, ProfileIndexer indexer) {
        this.properties = properties;
        this.profiles = profiles;
        this.indexer = indexer;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.isReindexOnStart()) {
            log.info("search.reindex.done profiles={}", reindexAll());
        }
    }

    /** @return how many profiles were published */
    long reindexAll() {
        long published = 0;
        int page = 0;
        Page<Profile> batch;
        do {
            batch = profiles.search(ProfileSearchCriteria.builder().build(), PageRequest.of(page++, SearchConstants.REINDEX_PAGE_SIZE, Sort.by(SearchConstants.REINDEX_SORT_FIELD)));
            batch.forEach(indexer::index);
            published += batch.getNumberOfElements();
        } while (batch.hasNext());
        return published;
    }
}
