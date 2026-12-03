package com.rider.workflowservice.service;

import com.rider.workflowservice.notification.NotificationEvents;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.ExclusiveGateway;
import org.flowable.bpmn.model.FlowableListener;
import org.flowable.bpmn.model.ImplementationType;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.ScriptTask;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.StartEvent;
import org.flowable.bpmn.model.UserTask;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The allowlist for definitions deployed from the browser: each rule is exercised on a model built in code. */
class ProcessDefinitionRulesTest {

    private static Process process(String id, boolean executable) {
        Process p = new Process();
        p.setId(id);
        p.setExecutable(executable);
        return p;
    }

    private static BpmnModel model(Process p) {
        BpmnModel model = new BpmnModel();
        model.addProcess(p);
        return model;
    }

    private static UserTask task(Process p, String id) {
        UserTask t = new UserTask();
        t.setId(id);
        p.addFlowElement(t);
        return t;
    }

    private static FlowableListener listener(String type, String implementation) {
        FlowableListener l = new FlowableListener();
        l.setImplementationType(type);
        l.setImplementation(implementation);
        return l;
    }

    private static boolean mentions(List<String> errors, String fragment) {
        return errors.stream().anyMatch(e -> e.contains(fragment));
    }

    @Test
    void aMinimalExecutableProcessIsAccepted() {
        Process p = process("Good_1", true);
        p.addFlowElement(new StartEvent());
        task(p, "t");

        assertEquals(List.of(), ProcessDefinitionRules.violations(model(p)));
    }

    @Test
    void exactlyOneProcessIsRequired() {
        assertTrue(mentions(ProcessDefinitionRules.violations(new BpmnModel()), "exactly one process"));

        BpmnModel two = new BpmnModel();
        two.addProcess(process("A", true));
        two.addProcess(process("B", true));
        assertTrue(mentions(ProcessDefinitionRules.violations(two), "found 2"));
    }

    @Test
    void processIdExecutableFlagAndListenersAreChecked() {
        Process p = process("1-bad id", false);
        p.getEventListeners().add(new org.flowable.bpmn.model.EventListener());
        p.getExecutionListeners().add(listener(ImplementationType.IMPLEMENTATION_TYPE_CLASS, "evil.Class"));

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertTrue(mentions(errors, "process id must start with a letter"));
        assertTrue(mentions(errors, "must be executable"));
        assertTrue(mentions(errors, "Process event listeners are not allowed"));
        assertTrue(mentions(errors, "listener other than"));
    }

    @Test
    void onlyTheBundledCallbackListenerIsAllowed() {
        Process p = process("P", true);
        UserTask ok = task(p, "ok");
        ok.getExecutionListeners().add(listener(ImplementationType.IMPLEMENTATION_TYPE_DELEGATEEXPRESSION, ProcessDefinitionRules.ALLOWED_LISTENER));
        UserTask wrongBean = task(p, "wrongBean");
        wrongBean.setName("Wrong bean");
        wrongBean.getExecutionListeners().add(listener(ImplementationType.IMPLEMENTATION_TYPE_DELEGATEEXPRESSION, "${otherBean}"));

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("'Wrong bean'"), "the step's name is used when it has one");
    }

    @Test
    void elementsOutsideTheAllowlistAreRejected() {
        Process p = process("P", true);
        ScriptTask script = new ScriptTask();
        script.setId("s1");
        p.addFlowElement(script);

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertTrue(mentions(errors, "'s1' is a ScriptTask"));
    }

    @Test
    void endEventOutcomeMustBeApprovedOrRejected() {
        Process p = process("P", true);
        p.addFlowElement(endWithOutcome("e1", " approved "));
        p.addFlowElement(endWithOutcome("e2", "REJECTED"));
        p.addFlowElement(endWithOutcome("e3", ""));
        p.addFlowElement(endWithOutcome("e4", "MAYBE"));

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("e4"));
    }

    private static EndEvent endWithOutcome(String id, String outcome) {
        EndEvent end = new EndEvent();
        end.setId(id);
        end.addAttribute(attribute(NotificationEvents.ATTR_OUTCOME, outcome));
        return end;
    }

    private static org.flowable.bpmn.model.ExtensionAttribute attribute(String name, String value) {
        org.flowable.bpmn.model.ExtensionAttribute a = new org.flowable.bpmn.model.ExtensionAttribute(NotificationEvents.EXTENSION_NAMESPACE, name);
        a.setValue(value);
        return a;
    }

    @Test
    void flowConditionsMustBePlainComparisonsAndSkipExpressionsAreForbidden() {
        Process p = process("P", true);
        p.addFlowElement(new ExclusiveGateway());
        SequenceFlow good = flow("f1", "${decision == 'APPROVED'}");
        SequenceFlow call = flow("f2", "${bean.run()}");
        SequenceFlow skip = flow("f3", null);
        skip.setSkipExpression("${true}");
        SequenceFlow blank = flow("f4", "  ");
        blank.setName("Named flow");
        p.addFlowElement(good);
        p.addFlowElement(call);
        p.addFlowElement(skip);
        p.addFlowElement(blank);

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertEquals(2, errors.size());
        assertTrue(mentions(errors, "condition of flow 'f2'"));
        assertTrue(mentions(errors, "Skip expressions are not allowed (flow 'f3')"));
    }

    private static SequenceFlow flow(String id, String condition) {
        SequenceFlow f = new SequenceFlow();
        f.setId(id);
        f.setConditionExpression(condition);
        return f;
    }

    @Test
    void userTaskFieldsMustBeLiteralsOrASingleVariable() {
        Process p = process("P", true);
        UserTask t = task(p, "t");
        t.setAssignee("${bean.name}");
        t.setOwner("#{x}");
        t.setFormKey("${a} ${b}");
        t.setCategory("${ok}");

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertTrue(mentions(errors, "assignee must be a plain value"));
        assertTrue(mentions(errors, "owner must be a plain value"));
        assertTrue(mentions(errors, "formKey must be a plain value"));
        assertFalse(mentions(errors, "category"));
    }

    @Test
    void slaMustBeAReasonableIsoDurationOrDateTime() {
        assertTrue(ProcessDefinitionRules.isValidDueDate("PT8H"));
        assertTrue(ProcessDefinitionRules.isValidDueDate(" P2DT12H "));
        assertFalse(ProcessDefinitionRules.isValidDueDate("PT10S"), "under a minute");
        assertFalse(ProcessDefinitionRules.isValidDueDate("P400D"), "over a year");
        assertFalse(ProcessDefinitionRules.isValidDueDate("-PT8H"), "must start with P");
        assertFalse(ProcessDefinitionRules.isValidDueDate("soon"));
        assertTrue(ProcessDefinitionRules.isValidDueDate("2030-01-01T10:00:00+05:30"));
        assertTrue(ProcessDefinitionRules.isValidDueDate("2030-01-01T10:00:00"));
        assertFalse(ProcessDefinitionRules.isValidDueDate("2030-13-45T10:00:00"));

        Process p = process("P", true);
        task(p, "bad").setDueDate("later");
        UserTask variable = task(p, "var");
        variable.setDueDate("${dueIn}");
        UserTask fine = task(p, "fine");
        fine.setDueDate("PT8H");
        List<String> errors = ProcessDefinitionRules.violations(model(p));
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("the SLA (dueDate)"));
    }

    @Test
    void taskListenersAreNotAllowed() {
        Process p = process("P", true);
        task(p, "t").getTaskListeners().add(new FlowableListener());

        assertTrue(mentions(ProcessDefinitionRules.violations(model(p)), "Task listeners are not allowed"));
    }

    @Test
    void aStepIsForOneKindOfAssigneeOnly() {
        Process p = process("P", true);
        UserTask mixed = task(p, "mixed");
        mixed.setAssignee("u1");
        mixed.setCandidateUsers(List.of("u2"));
        mixed.setCandidateGroups(List.of("REVIEWER", "dept:SALES"));
        UserTask retired = task(p, "retired");
        retired.setCandidateGroups(List.of("group:OLD"));
        UserTask rolesOnly = task(p, "rolesOnly");
        rolesOnly.setCandidateGroups(List.of("A", "B"));

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertTrue(errors.stream().anyMatch(e -> e.contains("'mixed'") && e.contains("choose only one")));
        assertTrue(errors.stream().anyMatch(e -> e.contains("'retired'") && e.contains("groups no longer exist")));
        assertFalse(errors.stream().anyMatch(e -> e.contains("'rolesOnly'")));
    }

    @Test
    void notificationChannelsMustBeKnownAndNoneStandsAlone() {
        Process p = process("P", true);
        UserTask ok = task(p, "ok");
        ok.addAttribute(attribute(NotificationEvents.ATTR_CHANNELS, "email, sms"));
        UserTask none = task(p, "none");
        none.addAttribute(attribute(NotificationEvents.ATTR_CHANNELS, "NONE"));
        UserTask unknown = task(p, "unknown");
        unknown.addAttribute(attribute(NotificationEvents.ATTR_CHANNELS, "PIGEON"));
        UserTask mix = task(p, "mix");
        mix.addAttribute(attribute(NotificationEvents.ATTR_CHANNELS, "NONE,EMAIL"));
        UserTask blank = task(p, "blank");
        blank.addAttribute(attribute(NotificationEvents.ATTR_CHANNELS, " "));

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertEquals(2, errors.size());
        assertTrue(mentions(errors, "'PIGEON' is not one of"));
        assertTrue(mentions(errors, "NONE cannot be combined"));
    }

    @Test
    void reminderDurationsAreBoundedAndRepeatsAreNotTooFrequent() {
        Process p = process("P", true);
        UserTask ok = task(p, "ok");
        ok.addAttribute(attribute(NotificationEvents.ATTR_REMIND_BEFORE, "PT2H"));
        ok.addAttribute(attribute(NotificationEvents.ATTR_REPEAT_EVERY, "PT30M"));
        UserTask garbage = task(p, "garbage");
        garbage.addAttribute(attribute(NotificationEvents.ATTR_REMIND_BEFORE, "soon"));
        UserTask tooOften = task(p, "tooOften");
        tooOften.addAttribute(attribute(NotificationEvents.ATTR_REPEAT_EVERY, "PT5M"));
        UserTask blank = task(p, "blank");
        blank.addAttribute(attribute(NotificationEvents.ATTR_REPEAT_EVERY, ""));

        List<String> errors = ProcessDefinitionRules.violations(model(p));

        assertEquals(2, errors.size());
        assertTrue(mentions(errors, "remindBefore must be an ISO duration"));
        assertTrue(mentions(errors, "repeatEvery must be at least 15 minutes"));
    }

    @Test
    void literalAndVariableDetection() {
        assertTrue(ProcessDefinitionRules.isLiteralOrVariable("plain"));
        assertTrue(ProcessDefinitionRules.isLiteralOrVariable(" ${ who } "));
        assertFalse(ProcessDefinitionRules.isLiteralOrVariable("${a.b}"));
        assertFalse(ProcessDefinitionRules.isLiteralOrVariable("x ${a}"));
        assertFalse(ProcessDefinitionRules.isLiteralOrVariable("#{a}"));
    }
}
