package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.ProcessDefinitionDetail;
import com.rider.workflowservice.dto.ProcessDefinitionSummary;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each console deployment keeps who made it and why, so a process's versions read as its change log. */
@SpringBootTest
class DefinitionChangeLogIntegrationTest {

    private static String xml(String key, String stepName) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             targetNamespace="http://rider.com/workflow">
                  <process id="%s" name="Change log test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="t" name="%s"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                    <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>
                  </process>
                </definitions>""".formatted(key, stepName);
    }

    @Autowired
    private ProcessDefinitionService definitions;
    @MockBean
    private UamUserDirectory directory;

    @Test
    void aDeployedVersionRecordsItsDeployerAndChangeNote() {
        ProcessDefinitionSummary first = definitions.deploy(xml("changelog-test", "Review"), "admin-1", "  First version  ");
        ProcessDefinitionSummary second = definitions.deploy(xml("changelog-test", "Review twice"), "admin-2", "Renamed the step for clarity");

        assertEquals("admin-1", first.deployedBy());
        assertEquals("First version", first.note());
        assertEquals("admin-2", second.deployedBy());
        assertEquals("Renamed the step for clarity", second.note());

        ProcessDefinitionDetail detail = definitions.get("changelog-test", null);
        assertEquals(2, detail.versions().size());
        // Newest first, each with its own entry.
        assertEquals("admin-2", detail.versions().get(0).deployedBy());
        assertEquals("admin-1", detail.versions().get(1).deployedBy());
        assertEquals("Renamed the step for clarity", detail.versions().get(0).note());
    }

    @Test
    void aDeployWithoutANoteStillRecordsWhoButHasNoNote() {
        ProcessDefinitionSummary version = definitions.deploy(xml("changelog-nonote", "Review"), "admin-3");

        assertEquals("admin-3", version.deployedBy());
        assertNull(version.note());
    }

    @Test
    void aVersionBundledWithTheServiceHasNoDeployer() {
        ProcessDefinitionDetail bundled = definitions.get("generic-review", null);

        assertTrue(bundled.versions().stream().allMatch(v -> v.deployedBy() == null && v.note() == null));
    }
}
