package com.railcab.config.qa.application;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaReleaseNames;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;

/**
 * Chooses the next release name of an environment and suite: round = 1 + the number of distinct releases already
 * stored for that environment, suite and UTC calendar day.
 */
@Component
public class QaReleaseAllocator {

    private final QaRunRepository runs;

    public QaReleaseAllocator(QaRunRepository runs) {
        this.runs = runs;
    }

    /**
     * The next release name.
     *
     * @param environment environment of the run
     * @param suite       suite of the run
     * @param at          the run's start; its UTC day decides the date and the round
     * @return a name such as {@code QA_REG_OCT26_R2}
     */
    public String next(String environment, String suite, Instant at) {
        QaRunFilter day = new QaRunFilter(environment, null, suite, null, QaReleaseNames.dayStart(at),
                QaReleaseNames.dayEnd(at));
        List<QaRunSummary> sameDay = runs.findRecent(day, QaConstants.MAX_OVERVIEW_RUNS);
        long distinct = sameDay.stream().map(QaRunSummary::release).collect(Collectors.toSet()).size();
        return QaReleaseNames.build(environment, suite, at, (int) distinct + 1);
    }
}
