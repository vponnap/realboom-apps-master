package com.railcab.reports.execution.command;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Executes report commands with consistent step logging and timing.
 */
@Component
@Slf4j
public class ReportExecutionCommandRunner {

    public <T> T run(ReportExecutionCommand<T> command) throws Exception {
        long stepStart = System.currentTimeMillis();
        log.info("Step {}: {}", command.stepNumber(), command.description());
        T result = command.execute();
        log.info("Step {} completed in {} ms", command.stepNumber(), System.currentTimeMillis() - stepStart);
        return result;
    }
}
