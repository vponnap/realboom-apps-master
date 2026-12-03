package com.railcab.reports.tenant;

import org.springframework.core.task.TaskDecorator;

/**
 * Carries the organization bound at submit time over to the pool thread that runs the task, so asynchronous work started
 * by a request keeps working inside that organization.
 */
public class TenantContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        return TenantContext.wrap(runnable);
    }
}
