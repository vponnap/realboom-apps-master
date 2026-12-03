package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.security.AuthPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Requests still running move to the newest version of their flow when the step they wait at still exists. */
@SpringBootTest
class ProcessMigrationIntegrationTest {

    private static final AuthPrincipal ROOT = AuthPrincipal.elevated("root", "ADMIN", List.of("SUPER_ADMIN"));

    private static String flow(String key, String... steps) {
        StringBuilder tasks = new StringBuilder();
        StringBuilder flows = new StringBuilder();
        String previous = "s";
        for (String step : steps) {
            tasks.append("<userTask id=\"%s\" name=\"%s\"/>".formatted(step, step.toUpperCase()));
            flows.append("<sequenceFlow id=\"to_%s\" sourceRef=\"%s\" targetRef=\"%s\"/>".formatted(step, previous, step));
            previous = step;
        }
        flows.append("<sequenceFlow id=\"to_e\" sourceRef=\"%s\" targetRef=\"e\"/>".formatted(previous));
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" targetNamespace="http://rider.com/workflow">
                  <process id="%s" name="Migration test" isExecutable="true">
                    <startEvent id="s"/>%s<endEvent id="e"/>%s
                  </process>
                </definitions>""".formatted(key, tasks, flows);
    }

    @Autowired
    private ProcessDefinitionService definitions;
    @Autowired
    private ProcessMigrationService migration;
    @Autowired
    private WorkflowService workflow;
    @MockBean
    private UamUserDirectory directory;

    private String start(String key) {
        return workflow.startProcessInstance(key, new StartProcessInstanceRequest("T", "x", "http://localhost/none", null)).instanceId();
    }

    private TaskResponse openTask(String key, String instance) {
        return workflow.findTasks(key, null, TaskView.ALL, ROOT).stream().filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
    }

    @Test
    void aRunningRequestMovesToTheNewVersionAndFindsTheStepsAddedThere() {
        definitions.deploy(flow("migrate-ok", "check"), "admin", "v1");
        String instance = start("migrate-ok");
        definitions.deploy(flow("migrate-ok", "check", "extra"), "admin", "v2 adds a step");

        ProcessMigrationService.MigrationResult dry = migration.migrate("migrate-ok", true, "admin");
        assertEquals(2, dry.latestVersion());
        assertEquals(1, dry.candidates());
        assertEquals(1, dry.movable());
        assertTrue(dry.problems().isEmpty());
        // A dry run changes nothing: the request is still on version 1.
        assertEquals(1, definitionVersionOf(instance));

        ProcessMigrationService.MigrationResult done = migration.migrate("migrate-ok", false, "admin");
        assertEquals(1, done.movable());
        assertEquals(2, definitionVersionOf(instance));

        // It carries on through the old step and into the step that only exists in version 2.
        workflow.completeTask(openTask("migrate-ok", instance).taskId(), new CompleteTaskRequest(Map.of()), ROOT);
        assertEquals("EXTRA", openTask("migrate-ok", instance).taskName());

        // Nothing is left to move.
        assertEquals(0, migration.migrate("migrate-ok", false, "admin").candidates());
    }

    @Test
    void aRequestWaitingAtAStepTheNewVersionRemovedStaysAndIsReported() {
        definitions.deploy(flow("migrate-gone", "first", "second"), "admin", "v1");
        String stuck = start("migrate-gone");
        workflow.completeTask(openTask("migrate-gone", stuck).taskId(), new CompleteTaskRequest(Map.of()), ROOT);   // now at "second"
        String ok = start("migrate-gone");                                                                       // still at "first"
        definitions.deploy(flow("migrate-gone", "first", "third"), "admin", "v2 replaces second with third");

        ProcessMigrationService.MigrationResult result = migration.migrate("migrate-gone", false, "admin");

        assertEquals(2, result.candidates());
        assertEquals(1, result.movable());
        assertEquals(1, result.problems().size());
        assertEquals(stuck, result.problems().get(0).instanceId());
        assertFalse(result.problems().get(0).reasons().isEmpty());
        assertEquals(1, definitionVersionOf(stuck));
        assertEquals(2, definitionVersionOf(ok));
    }

    @Test
    void anUnknownFlowIsNotFound() {
        assertThrows(NotFoundException.class, () -> migration.migrate("no-such-flow", true, "admin"));
    }

    private int definitionVersionOf(String instance) {
        return workflowDefinitionVersion(instance);
    }

    @Autowired
    private org.flowable.engine.RuntimeService runtime;

    private int workflowDefinitionVersion(String instance) {
        return runtime.createProcessInstanceQuery().processInstanceId(instance).singleResult().getProcessDefinitionVersion();
    }
}
