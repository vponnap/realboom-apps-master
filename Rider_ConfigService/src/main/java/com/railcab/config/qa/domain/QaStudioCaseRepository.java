package com.railcab.config.qa.domain;

import java.util.List;
import java.util.Optional;

/** Port for studio cases; implemented by a JPA adapter (postgres) and a MongoDB adapter (mongo). */
public interface QaStudioCaseRepository {

    /**
     * Stores a new case and gives it the next number. The number comes from a counter that only goes up, so a number is
     * never reused, not even after the case is deleted (a number may be skipped when a store fails).
     *
     * @param template the case; its number is ignored
     * @return the stored case with its number and version 0
     */
    QaStudioCase create(QaStudioCase template);

    /**
     * Replaces a stored case when the version matches.
     *
     * @return the stored case with its new version
     * @throws QaConflictException when the stored version is not the given one
     */
    QaStudioCase update(QaStudioCase changed);

    Optional<QaStudioCase> findById(String id);

    /** A page by case number and how many match. Size is already capped by the caller. */
    QaStudioSlice search(QaStudioCaseFilter filter, int page, int size);

    /** The enabled cases by case number, at most {@code limit}. */
    List<QaStudioCase> findEnabled(int limit);

    /** Removes one; false when there was none. */
    boolean deleteById(String id);
}
