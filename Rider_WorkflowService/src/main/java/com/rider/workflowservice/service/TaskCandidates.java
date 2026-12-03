package com.rider.workflowservice.service;

import lombok.RequiredArgsConstructor;
import org.flowable.identitylink.api.IdentityLinkInfo;
import org.flowable.identitylink.api.IdentityLinkType;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Who a task is for. A step is offered to named users, to every holder of a UAM role, or to the people in a
 * department of the organization (see {@link AssignmentTokens}); once someone holds it, it is theirs alone. The task must have been loaded with its
 * identity links.
 */
@Component
@RequiredArgsConstructor
public class TaskCandidates {

    private final UamUserDirectory userDirectory;

    /** The people a task is for: its assignee, else the users, role holders and department members it is offered to. */
    public Set<String> of(Task task) {
        if (task.getAssignee() != null && !task.getAssignee().isBlank()) {
            return new LinkedHashSet<>(Set.of(task.getAssignee()));
        }
        return offeredTo(task);
    }

    /** The people a task is offered to, ignoring any assignee: the pool a step is allocated from. */
    public Set<String> offeredTo(Task task) {
        Set<String> ids = new LinkedHashSet<>();
        List<? extends IdentityLinkInfo> links = task.getIdentityLinks() == null ? List.of() : task.getIdentityLinks();
        for (IdentityLinkInfo link : links) {
            if (!IdentityLinkType.CANDIDATE.equals(link.getType())) {
                continue;
            }
            if (link.getUserId() != null) {
                ids.add(link.getUserId());
            } else if (link.getGroupId() != null) {
                String group = link.getGroupId();
                if (AssignmentTokens.isDepartment(group)) {
                    ids.addAll(departmentMembers(task, group));
                } else {
                    ids.addAll(userDirectory.userIdsWithRole(group));
                }
            }
        }
        return ids;
    }

    /**
     * The people in a department token's department. The organization is the one in the token, or for a plain
     * {@code dept:<code>} the one the request belongs to (its {@code organizationId}); with neither nobody is offered the step.
     */
    private List<String> departmentMembers(Task task, String token) {
        String organization = AssignmentTokens.departmentOrganization(token);
        if (organization == null && task.getProcessVariables() != null) {
            Object value = task.getProcessVariables().get(ORGANIZATION_VARIABLE);
            organization = value == null ? null : value.toString();
        }
        return userDirectory.departmentMembers(organization, AssignmentTokens.departmentCode(token)).userIds();
    }

    /** The request variable that says which organization a request belongs to. */
    public static final String ORGANIZATION_VARIABLE = "organizationId";
}
