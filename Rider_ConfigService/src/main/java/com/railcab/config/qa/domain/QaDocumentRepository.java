package com.railcab.config.qa.domain;

import java.util.List;
import java.util.Optional;

/** Port for QA documents; implemented by a JPA adapter (postgres) and a MongoDB adapter (mongo). */
public interface QaDocumentRepository {

    /** Creates the document or replaces the one with the same name. */
    void save(QaDocument document);

    Optional<QaDocument> findByName(String name);

    /**
     * Up to {@code limit} documents without content, most recently updated first, then by name.
     *
     * @param category QA or API; null for both
     */
    List<QaDocumentInfo> findInfos(String category, int limit);

    /** Removes one; false when there was none. */
    boolean deleteByName(String name);
}
