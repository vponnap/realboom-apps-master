package com.rider.workflowservice.service;

import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.stereotype.Service;

import java.util.Comparator;

/**
 * Answers whether a process can be started: a definition with the key is deployed, its latest version visible to the
 * organization is not suspended. Read-only.
 *
 * <p>Organizations: a deployment may belong to one organization (Flowable's tenant id) or be shared (none). A shared
 * definition counts for everyone; an organization's own counts only for that organization, so another organization's
 * definition is never reported as existing.
 */
@Service
@RequiredArgsConstructor
public class ProcessAvailabilityService {

    private final RepositoryService repositoryService;

    /**
     * @param processKey the process definition key, e.g. {@code generic-review}
     * @param tenantId   the organization asking
     * @return true when a startable definition of the key is visible to the organization
     * @throws WorkflowException when either value is blank
     */
    public boolean isAvailable(String processKey, String tenantId) {
        if (processKey == null || processKey.isBlank() || tenantId == null || tenantId.isBlank()) {
            throw new WorkflowException(ProcessAvailabilityConstants.MSG_PARAMS_REQUIRED);
        }
        TenantAccess.Scope scope = new TenantAccess.Scope(false, tenantId.trim());
        return repositoryService.createProcessDefinitionQuery().processDefinitionKey(processKey.trim()).list().stream()
                .filter(d -> scope.allows(d.getTenantId()))
                .max(Comparator.comparingInt(ProcessDefinition::getVersion))
                .map(d -> !d.isSuspended())
                .orElse(false);
    }
}
