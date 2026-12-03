package com.railcab.config.qa.domain;

import java.util.List;

/**
 * A stored QA run.
 *
 * @param summary   index fields
 * @param scenarios the scenarios, in upload order
 */
public record QaRun(QaRunSummary summary, List<QaScenario> scenarios) {
}
