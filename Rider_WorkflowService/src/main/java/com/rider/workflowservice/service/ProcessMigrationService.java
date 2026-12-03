package com.rider.workflowservice.service;

import com.rider.workflowservice.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.migration.ProcessInstanceMigrationBuilder;
import org.flowable.engine.migration.ProcessInstanceMigrationValidationResult;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Moves requests that are still running onto the newest version of their flow. A new version only applies to requests
 * started after it was deployed; this brings the in-flight ones along. Steps are matched by their id, so a request can
 * move when the step it is waiting at still exists, under the same id, in the new version. Each request is moved on
 * its own, so one that cannot move never holds up the others.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProcessMigrationService {

    /** Most problems listed back, so the answer stays small when a whole batch cannot move. */
    static final int MAX_PROBLEMS = 50;

    private final RepositoryService repositoryService;
    private final RuntimeService runtimeService;
    /** Flowable's own migration API (not this class). */
    private final org.flowable.engine.ProcessMigrationService flowableMigration;

    /** One request that could not be moved, and why. */
    public record Problem(String instanceId, int fromVersion, List<String> reasons) {
    }

    /**
     * @param candidates running requests of this flow that are on an older version
     * @param movable    of those, the ones that can move (dry run) or did move (real run)
     */
    public record MigrationResult(String key, int latestVersion, boolean dryRun, int candidates, int movable, List<Problem> problems) {
    }

    /** Checks (dry run) or performs the move of every older-version running request of {@code key} to its latest version. */
    public MigrationResult migrate(String key, boolean dryRun, String by) {
        ProcessDefinition latest = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(key).latestVersion().singleResult();
        if (latest == null) {
            throw new NotFoundException("Process definition not found: " + key);
        }
        List<ProcessInstance> candidates = runtimeService.createProcessInstanceQuery()
                .processDefinitionKey(key).list().stream()
                .filter(instance -> !latest.getId().equals(instance.getProcessDefinitionId()))
                .toList();

        int movable = 0;
        List<Problem> problems = new ArrayList<>();
        for (ProcessInstance instance : candidates) {
            ProcessInstanceMigrationBuilder builder = flowableMigration.createProcessInstanceMigrationBuilder()
                    .migrateToProcessDefinition(latest.getId());
            try {
                ProcessInstanceMigrationValidationResult check = builder.validateMigration(instance.getId());
                if (!check.isMigrationValid()) {
                    addProblem(problems, instance, check.getValidationMessages());
                    continue;
                }
                if (!dryRun) {
                    builder.migrate(instance.getId());
                }
                movable++;
            } catch (Exception e) {
                addProblem(problems, instance, List.of(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            }
        }
        log.info("workflow.migration by={} key={} toVersion={} dryRun={} candidates={} movable={} problems={}",
                by, key, latest.getVersion(), dryRun, candidates.size(), movable, problems.size());
        return new MigrationResult(key, latest.getVersion(), dryRun, candidates.size(), movable, List.copyOf(problems));
    }

    private void addProblem(List<Problem> problems, ProcessInstance instance, List<String> reasons) {
        if (problems.size() < MAX_PROBLEMS) {
            problems.add(new Problem(instance.getId(), instance.getProcessDefinitionVersion() == null ? 0 : instance.getProcessDefinitionVersion(),
                    List.copyOf(reasons)));
        }
    }
}
