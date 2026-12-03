package com.rider.workflowservice.allocation;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.workflowservice.service.TaskAudit;
import com.rider.workflowservice.service.TaskCandidates;
import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Hands a newly opened step to one person, according to the allocation policy for its process
 * ({@link AllocationSettings}). Called from the engine as the task is created, inside the same transaction, so the step
 * is never visible half-allocated. It never stops a step from opening: if the people it is offered to cannot be worked
 * out (for example UAM is down) the step simply stays in the pool for someone to claim.
 */
@Slf4j
@Component
public class TaskAllocator {

    private final TaskService taskService;
    private final RepositoryService repositoryService;
    private final TaskCandidates candidates;
    private final AllocationSettings settings;
    private final AllocationCursorRepository cursors;
    private final TaskAudit audit;
    private final AllocationReporter reporter;

    public TaskAllocator(TaskService taskService, RepositoryService repositoryService, TaskCandidates candidates,
                         AllocationSettings settings, AllocationCursorRepository cursors, TaskAudit audit,
                         AllocationReporter reporter) {
        this.taskService = taskService;
        this.repositoryService = repositoryService;
        this.candidates = candidates;
        this.settings = settings;
        this.cursors = cursors;
        this.audit = audit;
        this.reporter = reporter;
    }

    /** Allocates the task if its process asks for it and it has no assignee yet; otherwise does nothing. */
    public void allocate(String taskId) {
        try {
            allocateTask(taskId);
        } catch (DownstreamUnavailableException e) {
            log.warn("workflow.allocation.skipped taskId={} reason=people-unavailable ({})", taskId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("workflow.allocation.failed taskId={} reason={}", taskId, e.getMessage(), e);
        }
    }

    private void allocateTask(String taskId) {
        Task task = taskService.createTaskQuery().taskId(taskId).includeIdentityLinks().singleResult();
        if (task == null || (task.getAssignee() != null && !task.getAssignee().isBlank())) {
            return;
        }
        String processKey = repositoryService.getProcessDefinition(task.getProcessDefinitionId()).getKey();
        AllocationStrategy strategy = settings.strategyFor(processKey);
        if (strategy == AllocationStrategy.POOL) {
            return;
        }
        List<String> pool = List.copyOf(candidates.offeredTo(task));
        if (pool.isEmpty()) {
            return;
        }
        String cursorKey = processKey + ":" + task.getTaskDefinitionKey();
        String last = cursors.lockAndReadLast(cursorKey);
        Optional<String> chosen = strategy == AllocationStrategy.LEAST_LOADED
                ? AllocationPicker.leastLoaded(pool, openTasksOf(pool), last)
                : AllocationPicker.roundRobin(pool, last);
        if (chosen.isEmpty()) {
            return;
        }
        cursors.saveLast(cursorKey, chosen.get());
        taskService.setAssignee(task.getId(), chosen.get());
        audit.action(task.getId(), task.getProcessInstanceId(), null, TaskAudit.ALLOCATED + ":" + chosen.get());
        reporter.reportIfAsked(task, chosen.get());
        log.info("workflow.allocation.assigned taskId={} process={} strategy={} assignee={}", taskId, processKey, strategy, chosen.get());
    }

    private Map<String, Long> openTasksOf(List<String> people) {
        Map<String, Long> load = new HashMap<>();
        for (String person : people) {
            load.put(person, taskService.createTaskQuery().taskAssignee(person).active().count());
        }
        return load;
    }
}
