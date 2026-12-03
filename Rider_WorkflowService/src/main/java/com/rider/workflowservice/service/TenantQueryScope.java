package com.rider.workflowservice.service;

import com.rider.workflowservice.security.TenantAccess;
import org.flowable.engine.history.HistoricProcessInstanceQuery;
import org.flowable.task.api.TaskQuery;
import org.flowable.task.api.history.HistoricTaskInstanceQuery;

/**
 * Limits engine queries to the organization a caller may reach. The organization of a request is its
 * {@link TaskCandidates#ORGANIZATION_VARIABLE} process variable; a caller with an organization gets that organization's
 * requests plus those with none (legacy), a person without one gets only those with none, and an unrestricted caller
 * (a backend service without an organization, or no caller) is not limited.
 */
final class TenantQueryScope {

    private TenantQueryScope() {
    }

    /** Limits an open-task query. */
    static void apply(TaskQuery query, TenantAccess.Scope scope) {
        if (scope.unrestricted()) {
            return;
        }
        if (scope.hasTenant()) {
            query.or().processVariableValueEquals(TaskCandidates.ORGANIZATION_VARIABLE, scope.tenantId())
                    .processVariableNotExists(TaskCandidates.ORGANIZATION_VARIABLE).endOr();
        } else {
            query.processVariableNotExists(TaskCandidates.ORGANIZATION_VARIABLE);
        }
    }

    /** Limits a finished-task query. */
    static void apply(HistoricTaskInstanceQuery query, TenantAccess.Scope scope) {
        if (scope.unrestricted()) {
            return;
        }
        if (scope.hasTenant()) {
            query.or().processVariableValueEquals(TaskCandidates.ORGANIZATION_VARIABLE, scope.tenantId())
                    .processVariableNotExists(TaskCandidates.ORGANIZATION_VARIABLE).endOr();
        } else {
            query.processVariableNotExists(TaskCandidates.ORGANIZATION_VARIABLE);
        }
    }

    /** Limits a request (process instance) history query. */
    static void apply(HistoricProcessInstanceQuery query, TenantAccess.Scope scope) {
        if (scope.unrestricted()) {
            return;
        }
        if (scope.hasTenant()) {
            query.or().variableValueEquals(TaskCandidates.ORGANIZATION_VARIABLE, scope.tenantId())
                    .variableNotExists(TaskCandidates.ORGANIZATION_VARIABLE).endOr();
        } else {
            query.variableNotExists(TaskCandidates.ORGANIZATION_VARIABLE);
        }
    }
}
