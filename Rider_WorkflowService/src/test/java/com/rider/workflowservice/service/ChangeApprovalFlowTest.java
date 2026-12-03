package com.rider.workflowservice.service;

import com.rider.workflowservice.notification.NotificationEvents;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.UserTask;
import org.flowable.common.engine.impl.util.io.InputStreamSource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The bundled change-approval process is deployed at start-up and passes the rules every admin-deployed flow must. */
@SpringBootTest
class ChangeApprovalFlowTest {

    @Autowired
    private RepositoryService repository;

    private static String xml() throws Exception {
        try (InputStream in = new ClassPathResource("processes/change-approval.bpmn20.xml").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static BpmnModel model() throws Exception {
        return new BpmnXMLConverter().convertToBpmnModel(
                new InputStreamSource(new ByteArrayInputStream(xml().getBytes(StandardCharsets.UTF_8))), true, true);
    }

    @Test
    void theBundledFlowIsDeployedAtStartUp() {
        ProcessDefinition latest = repository.createProcessDefinitionQuery().processDefinitionKey("change-approval")
                .latestVersion().singleResult();
        assertNotNull(latest);
        assertEquals("Change approval", latest.getName());
    }

    @Test
    void theBundledFlowPassesTheServicesOwnDefinitionRules() throws Exception {
        BpmnModel model = model();
        assertEquals(List.of(), ProcessDefinitionRules.violations(model));
    }

    @Test
    void theReviewStepIsOfferedToConfigCheckerAndTheEndsStateTheirOutcome() throws Exception {
        BpmnModel model = model();
        UserTask review = (UserTask) model.getMainProcess().getFlowElement("reviewChange");
        assertEquals(List.of("CONFIG_CHECKER"), review.getCandidateGroups());
        assertEquals("APPROVED", ((EndEvent) model.getMainProcess().getFlowElement("endApproved"))
                .getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_OUTCOME));
        assertEquals("REJECTED", ((EndEvent) model.getMainProcess().getFlowElement("endRejected"))
                .getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_OUTCOME));
    }
}
