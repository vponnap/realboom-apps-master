package com.railcab.reports.htmltemplate.domain;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Port: runs one render with a bounded number of concurrent renders and a time limit.
 */
public interface RenderExecutor {

    /**
     * @param work    the render
     * @param timeout longest wait for the result
     * @return the result of {@code work}
     * @throws HtmlTemplateLimitException  when the time limit is reached
     * @throws HtmlTemplateRenderException when no render slot is free ({@code busy}) or the work failed unexpectedly;
     *                                     domain exceptions thrown by {@code work} are rethrown as they are
     */
    <T> T run(Supplier<T> work, Duration timeout);
}
