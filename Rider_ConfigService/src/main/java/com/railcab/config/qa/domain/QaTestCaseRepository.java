package com.railcab.config.qa.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Port for the test case aggregates; implemented by a JPA adapter (postgres) and a MongoDB adapter (mongo). */
public interface QaTestCaseRepository {

    /** The stored test cases of this workspace and environment with these keys. */
    List<QaTestCase> findByKeys(String workspace, String environment, Collection<String> testKeys);

    /** Inserts or replaces (by id) all of them. */
    void saveAll(Collection<QaTestCase> testCases);

    /** The stored test cases of this workspace with these keys, in any environment. */
    List<QaTestCase> findByKeysInWorkspace(String workspace, Collection<String> testKeys);

    Optional<QaTestCase> findById(String id);

    /** Removes one; false when there was none. */
    boolean deleteById(String id);

    /** A page (lastRunAt descending, then id) and the number of matches. Size is already capped by the caller. */
    QaTestCaseSlice search(QaTestCaseFilter filter, int page, int size);

    /** Matches by latest status, ignoring the status of the filter. */
    QaStatusCounts counts(QaTestCaseFilter filter);

    /** The matches, newest first, at most {@code limit} (for analyses over the whole set). */
    List<QaTestCase> findForAnalysis(QaTestCaseFilter filter, int limit);

    /** Module, sub-module and environment of every test case of the workspace, at most {@code limit} rows. */
    List<QaFacetRow> findFacetRows(String workspace, int limit);
}
