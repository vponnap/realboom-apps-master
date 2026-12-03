package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.BpmnGraph;
import com.rider.workflowservice.dto.DefinitionValidationResult;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The rules for process definitions deployed from the admin console, and the graph used to draw them. */
class ProcessDefinitionServiceTest {

    /** validate() and graphOf() use no engine services. */
    private final UamUserDirectory directory = mock(UamUserDirectory.class);
    private final ProcessDefinitionService service = new ProcessDefinitionService(null, directory);

    private static String bundled() throws IOException {
        try (InputStream in = ProcessDefinitionServiceTest.class.getResourceAsStream("/processes/generic-review.bpmn20.xml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String process(String body) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:rider="http://rider.com/workflow/extensions"
                             targetNamespace="http://rider.com/workflow">
                  <process id="p1" name="P1" isExecutable="true">
                    <startEvent id="s"/>
                    %s
                    <endEvent id="e"/>
                  </process>
                </definitions>""".formatted(body);
    }

    @Test
    void theBundledProcessIsAccepted() throws IOException {
        DefinitionValidationResult result = service.validate(bundled());

        assertTrue(result.valid(), () -> String.join(" | ", result.errors()));
        assertEquals("generic-review", result.key());
    }

    @Test
    void theBundledOnboardingProcessCanBeEditedInTheConsole() throws IOException {
        String xml;
        try (InputStream in = ProcessDefinitionServiceTest.class.getResourceAsStream("/processes/onboarding-two-step-review.bpmn20.xml")) {
            xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        DefinitionValidationResult result = service.validate(xml);

        // A file shipped with the service must also satisfy the rules for console edits, otherwise it
        // could be viewed but never saved back after a change.
        assertTrue(result.valid(), () -> String.join(" | ", result.errors()));
        assertEquals("onboarding-two-step-review", result.key());
        assertEquals(7, service.graphOf(xml).nodes().size());
    }

    @Test
    void aSimpleStartToEndProcessWithAUserTaskIsAccepted() {
        DefinitionValidationResult result = service.validate(process("""
                <userTask id="t" name="Review" flowable:assignee="${reviewer}"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));

        assertTrue(result.valid(), () -> String.join(" | ", result.errors()));
    }

    @Test
    void aTaskAssignedToAnExistingUamUserIsAccepted() {
        when(directory.lookup("user-1")).thenReturn(UamUserDirectory.Lookup.FOUND);

        DefinitionValidationResult result = service.validate(process("""
                <userTask id="t" flowable:candidateUsers="user-1,user-2"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));

        assertTrue(result.valid(), () -> String.join(" | ", result.errors()));
    }

    @Test
    void aTaskAssignedToSomeoneUamDoesNotKnowIsRejected() {
        when(directory.lookup("ghost")).thenReturn(UamUserDirectory.Lookup.NOT_FOUND);

        DefinitionValidationResult result = service.validate(process("""
                <userTask id="t" name="Review" flowable:assignee="ghost"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(m -> m.contains("ghost") && m.contains("UAM")), result.errors().toString());
    }

    @Test
    void aCandidateGroupMustBeAUamRole() {
        when(directory.lookupRole("KYC_REVIEWER")).thenReturn(UamUserDirectory.Lookup.FOUND);
        when(directory.lookupRole("TYPO_ROLE")).thenReturn(UamUserDirectory.Lookup.NOT_FOUND);

        DefinitionValidationResult ok = service.validate(process("""
                <userTask id="t" name="Review" flowable:candidateGroups="KYC_REVIEWER"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));
        assertTrue(ok.valid(), () -> String.join(" | ", ok.errors()));

        DefinitionValidationResult bad = service.validate(process("""
                <userTask id="t" name="Review" flowable:candidateGroups="TYPO_ROLE"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));
        assertFalse(bad.valid());
        assertTrue(bad.errors().stream().anyMatch(m -> m.contains("TYPO_ROLE") && m.contains("role")), bad.errors().toString());
    }

    @Test
    void aStepSlaMustBeAnIsoDuration() {
        for (String ok : new String[]{"PT8H", "P1D", "P2DT12H", "PT30M", "PT1M", "P365D", "P14D"}) {
            DefinitionValidationResult result = service.validate(process(
                    "<userTask id=\"t\" name=\"Review\" flowable:dueDate=\"" + ok + "\"/>"
                    + "<sequenceFlow id=\"f1\" sourceRef=\"s\" targetRef=\"t\"/>"
                    + "<sequenceFlow id=\"f2\" sourceRef=\"t\" targetRef=\"e\"/>"));
            assertTrue(result.valid(), () -> ok + ": " + String.join(" | ", result.errors()));
        }
        for (String bad : new String[]{"8 hours", "tomorrow", "T8H", "8", "PT0M", "P366D", "P0D"}) {
            DefinitionValidationResult result = service.validate(process(
                    "<userTask id=\"t\" name=\"Review\" flowable:dueDate=\"" + bad + "\"/>"
                    + "<sequenceFlow id=\"f1\" sourceRef=\"s\" targetRef=\"t\"/>"
                    + "<sequenceFlow id=\"f2\" sourceRef=\"t\" targetRef=\"e\"/>"));
            assertFalse(result.valid(), bad);
            assertTrue(result.errors().stream().anyMatch(m -> m.contains("SLA")), result.errors().toString());
        }
    }

    @Test
    void aStepIsForOneKindOfAssigneeNotAMix() {
        when(directory.lookup("user-1")).thenReturn(UamUserDirectory.Lookup.FOUND);
        when(directory.lookupRole("KYC")).thenReturn(UamUserDirectory.Lookup.FOUND);
        String flows = "<sequenceFlow id=\"f1\" sourceRef=\"s\" targetRef=\"t\"/><sequenceFlow id=\"f2\" sourceRef=\"t\" targetRef=\"e\"/>";

        for (String single : new String[]{"flowable:assignee=\"user-1\"", "flowable:candidateUsers=\"user-1\"",
                "flowable:candidateGroups=\"KYC\""}) {
            DefinitionValidationResult ok = service.validate(process("<userTask id=\"t\" name=\"R\" " + single + "/>" + flows));
            assertTrue(ok.valid(), () -> single + ": " + String.join(" | ", ok.errors()));
        }
        for (String mix : new String[]{
                "flowable:assignee=\"user-1\" flowable:candidateUsers=\"user-1\"",
                "flowable:assignee=\"user-1\" flowable:candidateGroups=\"KYC\"",
                "flowable:candidateUsers=\"user-1\" flowable:candidateGroups=\"KYC\""}) {
            DefinitionValidationResult bad = service.validate(process("<userTask id=\"t\" name=\"R\" " + mix + "/>" + flows));
            assertFalse(bad.valid(), mix);
            assertTrue(bad.errors().stream().anyMatch(m -> m.contains("only one")), bad.errors().toString());
        }
    }

    @Test
    void notificationChannelsMustBeNmsChannelsOrNone() {
        when(directory.lookup("boss-1")).thenReturn(UamUserDirectory.Lookup.FOUND);
        when(directory.lookup("ghost")).thenReturn(UamUserDirectory.Lookup.NOT_FOUND);
        String flows = "<sequenceFlow id=\"f1\" sourceRef=\"s\" targetRef=\"t\"/><sequenceFlow id=\"f2\" sourceRef=\"t\" targetRef=\"e\"/>";

        for (String ok : new String[]{"rider:notifyChannels=\"IN_APP,EMAIL,WHATSAPP\"", "rider:notifyChannels=\"fcm_push, sms\"",
                "rider:notifyChannels=\"NONE\"", "rider:notifyChannels=\"EMAIL\" rider:escalateTo=\"boss-1\""}) {
            DefinitionValidationResult result = service.validate(process("<userTask id=\"t\" name=\"R\" " + ok + "/>" + flows));
            assertTrue(result.valid(), () -> ok + ": " + String.join(" | ", result.errors()));
        }
        for (String bad : new String[]{"rider:notifyChannels=\"TELEGRAM\"", "rider:notifyChannels=\"NONE,EMAIL\""}) {
            DefinitionValidationResult result = service.validate(process("<userTask id=\"t\" name=\"R\" " + bad + "/>" + flows));
            assertFalse(result.valid(), bad);
            assertTrue(result.errors().stream().anyMatch(m -> m.contains("notif")), result.errors().toString());
        }
        DefinitionValidationResult ghost = service.validate(process(
                "<userTask id=\"t\" name=\"R\" rider:escalateTo=\"ghost\"/>" + flows));
        assertFalse(ghost.valid());
        assertTrue(ghost.errors().stream().anyMatch(m -> m.contains("ghost")), ghost.errors().toString());
    }

    @Test
    void theRetiredGroupFormIsRefusedBecauseGroupsNoLongerExist() {
        DefinitionValidationResult bad = service.validate(process("""
                <userTask id="t" name="Review" flowable:candidateGroups="group:OPS"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));
        assertFalse(bad.valid());
        assertTrue(bad.errors().stream().anyMatch(m -> m.contains("no longer exist") && m.contains("role")), bad.errors().toString());
    }

    @Test
    void whenUamCannotBeReachedTheDefinitionIsNotAccepted() {
        when(directory.lookup("user-1")).thenReturn(UamUserDirectory.Lookup.UNAVAILABLE);

        DefinitionValidationResult result = service.validate(process("""
                <userTask id="t" flowable:assignee="user-1"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));

        assertFalse(result.valid());
    }

    @Test
    void variableReferencesAreNotLookedUpInUam() {
        service.validate(process("""
                <userTask id="t" flowable:assignee="${reviewer}"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));

        verify(directory, never()).lookup(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void aScriptTaskIsRejected() {
        DefinitionValidationResult result = service.validate(process("""
                <scriptTask id="x" name="Run" scriptFormat="groovy"><script>java.lang.System.exit(1)</script></scriptTask>
                <sequenceFlow id="f1" sourceRef="s" targetRef="x"/>
                <sequenceFlow id="f2" sourceRef="x" targetRef="e"/>"""));

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(m -> m.contains("ScriptTask")), result.errors().toString());
    }

    @Test
    void aServiceTaskCallingABeanIsRejected() {
        DefinitionValidationResult result = service.validate(process("""
                <serviceTask id="x" flowable:delegateExpression="${someBean}"/>
                <sequenceFlow id="f1" sourceRef="s" targetRef="x"/>
                <sequenceFlow id="f2" sourceRef="x" targetRef="e"/>"""));

        assertFalse(result.valid());
    }

    @Test
    void aListenerOtherThanTheCallbackIsRejected() {
        DefinitionValidationResult result = service.validate(process("""
                <userTask id="t">
                  <extensionElements><flowable:taskListener event="create" delegateExpression="${someBean}"/></extensionElements>
                </userTask>
                <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>"""));

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(m -> m.toLowerCase().contains("listener")), result.errors().toString());
    }

    @Test
    void conditionsMayNotCallMethodsOrReadProperties() {
        assertTrue(ProcessDefinitionRules.isSafeCondition("${decision == 'APPROVED'}"));
        assertTrue(ProcessDefinitionRules.isSafeCondition("${amount > 100 && !flagged}"));
        assertFalse(ProcessDefinitionRules.isSafeCondition("${bean.run()}"));
        assertFalse(ProcessDefinitionRules.isSafeCondition("${execution.processEngineConfiguration}"));
        assertFalse(ProcessDefinitionRules.isSafeCondition("${T(java.lang.Runtime).getRuntime()}"));
    }

    @Test
    void userTaskFieldsMustBeLiteralsOrASingleVariable() {
        assertTrue(ProcessDefinitionRules.isLiteralOrVariable("ops-team"));
        assertTrue(ProcessDefinitionRules.isLiteralOrVariable("${reviewer}"));
        assertFalse(ProcessDefinitionRules.isLiteralOrVariable("${users.find('x')}"));
        assertFalse(ProcessDefinitionRules.isLiteralOrVariable("a-${b}"));
    }

    @Test
    void malformedXmlIsReportedNotThrown() {
        DefinitionValidationResult result = service.validate("<definitions><process");

        assertFalse(result.valid());
        assertFalse(result.errors().isEmpty());
    }

    @Test
    void emptyXmlIsInvalid() {
        assertFalse(service.validate("   ").valid());
    }

    @Test
    void aFileWithTwoProcessesIsRejected() {
        String two = """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" targetNamespace="x">
                  <process id="a" isExecutable="true"><startEvent id="s1"/><endEvent id="e1"/>
                    <sequenceFlow id="f1" sourceRef="s1" targetRef="e1"/></process>
                  <process id="b" isExecutable="true"><startEvent id="s2"/><endEvent id="e2"/>
                    <sequenceFlow id="f2" sourceRef="s2" targetRef="e2"/></process>
                </definitions>""";

        DefinitionValidationResult result = service.validate(two);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(m -> m.contains("exactly one process")), result.errors().toString());
    }

    @Test
    void theGraphListsNodesWithTypesAndConditionedEdges() throws IOException {
        BpmnGraph graph = service.graphOf(bundled());

        assertEquals(5, graph.nodes().size());
        assertEquals(4, graph.edges().size());
        assertTrue(graph.nodes().stream().anyMatch(n -> n.id().equals("reviewTask") && n.type().equals("userTask")));
        assertTrue(graph.nodes().stream().anyMatch(n -> n.id().equals("decisionGateway") && n.type().equals("exclusiveGateway")));
        BpmnGraph.Edge approved = graph.edges().stream().filter(e -> e.id().equals("flowApproved")).findFirst().orElseThrow();
        assertEquals("endApproved", approved.target());
        assertEquals("decision == 'APPROVED'", approved.condition());
    }
}
