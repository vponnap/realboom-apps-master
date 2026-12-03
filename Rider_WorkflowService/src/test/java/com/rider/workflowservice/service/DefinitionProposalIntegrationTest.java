package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.DefinitionProposal;
import com.rider.workflowservice.dto.ProcessDefinitionDetail;
import com.rider.workflowservice.dto.ProcessDefinitionSummary;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.exception.WorkflowException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A change is proposed by one person and only takes effect when a different person approves it. */
@SpringBootTest
class DefinitionProposalIntegrationTest {

    private static String flow(String key, String stepName) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" targetNamespace="http://rider.com/workflow">
                  <process id="%s" name="Proposal test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="t" name="%s"/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                    <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>
                  </process>
                </definitions>""".formatted(key, stepName);
    }

    @Autowired
    private DefinitionProposalService proposals;
    @Autowired
    private ProcessDefinitionService definitions;
    @MockBean
    private UamUserDirectory directory;

    @Test
    void aProposalIsOnlyDeployedWhenSomeoneElseApprovesIt() {
        DefinitionProposal proposed = proposals.propose(flow("proposal-ok", "Review"), "  Add a review step ", "alice");
        assertEquals("PENDING", proposed.status());
        assertNull(proposed.xml());                       // listings and the answer leave the XML out
        assertEquals("proposal-ok", proposed.processKey());
        assertEquals("Add a review step", proposed.note());

        // Not deployed yet.
        assertThrows(NotFoundException.class, () -> definitions.get("proposal-ok", null));
        assertTrue(proposals.list("proposal-ok", "PENDING").stream().anyMatch(p -> p.id().equals(proposed.id())));
        assertNotNull(proposals.get(proposed.id()).xml());

        // The proposer cannot approve their own change.
        assertThrows(ForbiddenException.class, () -> proposals.approve(proposed.id(), "alice"));
        assertThrows(NotFoundException.class, () -> definitions.get("proposal-ok", null));

        ProcessDefinitionSummary deployed = proposals.approve(proposed.id(), "bob");

        assertEquals(1, deployed.version());
        assertEquals("alice", deployed.deployedBy());
        assertEquals("bob", deployed.approvedBy());
        assertEquals("Add a review step", deployed.note());
        ProcessDefinitionDetail detail = definitions.get("proposal-ok", null);
        assertEquals("bob", detail.versions().get(0).approvedBy());

        DefinitionProposal done = proposals.get(proposed.id());
        assertEquals("APPROVED", done.status());
        assertEquals("bob", done.decidedBy());
        assertEquals(1, done.deployedVersion());
        // A decided proposal cannot be decided again.
        assertThrows(WorkflowException.class, () -> proposals.approve(proposed.id(), "carol"));
        assertThrows(WorkflowException.class, () -> proposals.reject(proposed.id(), "carol", "too late"));
    }

    @Test
    void aProposalCanBeRejectedWithAReasonOrWithdrawnByItsProposer() {
        DefinitionProposal first = proposals.propose(flow("proposal-no", "Review"), "Change one", "alice");
        assertThrows(WorkflowException.class, () -> proposals.reject(first.id(), "bob", "  "));
        proposals.reject(first.id(), "bob", "Not needed");
        DefinitionProposal rejected = proposals.get(first.id());
        assertEquals("REJECTED", rejected.status());
        assertEquals("Not needed", rejected.decisionNote());
        assertEquals("bob", rejected.decidedBy());
        assertThrows(NotFoundException.class, () -> definitions.get("proposal-no", null));

        DefinitionProposal second = proposals.propose(flow("proposal-no", "Review again"), "Change two", "alice");
        assertThrows(ForbiddenException.class, () -> proposals.withdraw(second.id(), "bob"));
        proposals.withdraw(second.id(), "alice");
        assertEquals("WITHDRAWN", proposals.get(second.id()).status());
        assertThrows(WorkflowException.class, () -> proposals.approve(second.id(), "bob"));
    }

    @Test
    void onlyAChangeThatCouldBeDeployedCanBeProposed() {
        assertThrows(WorkflowException.class, () -> proposals.propose("<not-bpmn/>", "bad", "alice"));
        assertThrows(NotFoundException.class, () -> proposals.get("no-such-id"));
        assertTrue(proposals.list("proposal-bad", null).isEmpty());
    }

    @Test
    void theListFiltersByFlowAndStatusNewestFirst() throws InterruptedException {
        proposals.propose(flow("proposal-list", "One"), "first", "alice");
        Thread.sleep(15);
        DefinitionProposal newer = proposals.propose(flow("proposal-list", "Two"), "second", "alice");

        List<DefinitionProposal> pending = proposals.list("proposal-list", "pending");
        assertEquals(2, pending.size());
        assertEquals(newer.id(), pending.get(0).id());
        assertTrue(proposals.list("proposal-list", "APPROVED").isEmpty());
    }
}
