package com.rider.workflowservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.TaskService;
import org.flowable.identitylink.api.IdentityLinkInfo;
import org.flowable.identitylink.api.IdentityLinkType;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * When a step opens, turns each {@code dept:<code>} it is offered to into {@code dept:<organization>:<code>}, using the
 * organization the request belongs to. A person is then matched only by the departments they hold in their own
 * organization, so two organizations that both have a department called SALES never see each other's tasks.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DepartmentTaskTokens {

    private final TaskService taskService;

    public void qualify(String taskId) {
        try {
            Task task = taskService.createTaskQuery().taskId(taskId).includeProcessVariables().includeIdentityLinks().singleResult();
            if (task == null || task.getIdentityLinks() == null) {
                return;
            }
            Object organization = task.getProcessVariables() == null ? null : task.getProcessVariables().get(TaskCandidates.ORGANIZATION_VARIABLE);
            List<String> plain = task.getIdentityLinks().stream()
                    .filter(link -> IdentityLinkType.CANDIDATE.equals(link.getType()))
                    .map(IdentityLinkInfo::getGroupId)
                    .filter(group -> AssignmentTokens.isDepartment(group) && AssignmentTokens.departmentOrganization(group) == null)
                    .toList();
            for (String token : plain) {
                taskService.deleteCandidateGroup(taskId, token);
                if (organization == null || organization.toString().isBlank()) {
                    log.warn("workflow.department.no-organization taskId={} token={} (the request has no organizationId, so nobody is offered the step)",
                            taskId, token);
                    continue;
                }
                taskService.addCandidateGroup(taskId, AssignmentTokens.departmentToken(organization.toString().trim(),
                        AssignmentTokens.departmentCode(token)));
            }
        } catch (RuntimeException e) {
            log.error("workflow.department.qualify-failed taskId={} reason={}", taskId, e.getMessage(), e);
        }
    }
}
