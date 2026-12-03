package com.railcab.reports.execution.command;

/**
 * Command contract for a named execution step.
 */
public interface ReportExecutionCommand<T> {

    int stepNumber();

    String description();

    T execute() throws Exception;
}
