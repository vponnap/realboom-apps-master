package com.railcab.config.qa.domain;

import java.util.List;
import java.util.Optional;

/** Port for test sets; implemented by a JPA adapter (postgres) and a MongoDB adapter (mongo). */
public interface QaTestSetRepository {

    /**
     * Inserts the set (version null), or updates it when the id exists and the version matches.
     *
     * @return the stored set with its new version
     * @throws QaConflictException when the stored version is not the given one, or the name is taken
     */
    QaTestSet save(QaTestSet testSet);

    Optional<QaTestSet> findById(String id);

    Optional<QaTestSet> findByName(String name);

    /** By name, at most {@code limit}. */
    List<QaTestSet> findAll(int limit);

    /** Removes one; false when there was none. */
    boolean deleteById(String id);
}
