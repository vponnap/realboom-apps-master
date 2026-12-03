package com.rider.workflowservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.callback.CallbackConstants;
import com.rider.workflowservice.callback.CallbackDeliveryClient;
import com.rider.workflowservice.callback.CallbackOutboxService;
import com.rider.workflowservice.callback.CallbackRecord;
import com.rider.workflowservice.callback.CallbackRepository;
import com.rider.workflowservice.changerequest.ChangeRequestService;
import com.rider.workflowservice.changerequest.ChangeRequestView;
import com.rider.workflowservice.changerequest.SubmitChangeRequest;
import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.security.TenantAccess;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Organization separation against the real engine and H2: tasks, requests, reports, change requests and the callback
 * outbox of one organization are invisible to another, requests and rows from before organizations stay visible to all,
 * and a backend service without an organization sees everything.
 */
@SpringBootTest
class TenantSeparationIntegrationTest {

    private static final String KEY = "tenant-sep-test";
    private static final String CALLBACK_URL = "http://owner.test/api/internal/workflow-callback";
    private static final String DECISION = "decision";
    private static final String APPROVED = "APPROVED";

    private static final AuthPrincipal ALICE_A = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"), null, false, "org-a");
    private static final AuthPrincipal BOB_B = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"), null, false, "org-b");
    private static final AuthPrincipal CAROL_NONE = new AuthPrincipal("carol", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, List.of());

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://rider.com/test">
                <process id="tenant-sep-test" name="Tenant separation" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="t" name="Check"/>
                    <endEvent id="e">
                        <extensionElements>
                            <flowable:executionListener event="end" delegateExpression="${workflowCallbackListener}"/>
                        </extensionElements>
                    </endEvent>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                    <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>
                </process>
            </definitions>
            """;

    @MockBean
    private UamUserDirectory uam;
    @MockBean
    private CallbackDeliveryClient deliveryClient;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private InstanceTimelineService timelines;
    @Autowired
    private WorkflowReportService reports;
    @Autowired
    private RepositoryService repository;
    @Autowired
    private RuntimeService runtime;
    @Autowired
    private ChangeRequestService changeRequests;
    @Autowired
    private CallbackOutboxService outbox;
    @Autowired
    private CallbackRepository callbacks;

    private String instA;
    private String instB;
    private String instLegacy;

    @BeforeEach
    void startRequests() {
        repository.createDeployment().addString("tenant-sep-test.bpmn20.xml", BPMN).deploy();
        // The organization of each is decided by its caller, exactly as the controller does.
        instA = start("ref-a-" + UUID.randomUUID(), TenantAccess.resolve(ALICE_A, null));
        instB = start("ref-b-" + UUID.randomUUID(), TenantAccess.resolve(BOB_B, null));
        instLegacy = start("ref-l-" + UUID.randomUUID(), TenantAccess.resolve(SERVICE, null));
    }

    private String start(String reference, String organization) {
        return workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "s-" + reference, CALLBACK_URL,
                Map.of("reference", reference)), null, organization).instanceId();
    }

    private Set<String> instancesSeenBy(AuthPrincipal caller) {
        return workflow.findTaskPage(KEY, null, TaskView.ALL, caller, null, null).tasks().stream()
                .map(TaskResponse::processInstanceId).collect(Collectors.toSet());
    }

    private TaskResponse taskOf(String instance) {
        return workflow.findOpenTasksOfInstance(instance).get(0);
    }

    private static CompleteTaskRequest approve() {
        return new CompleteTaskRequest(Map.of(DECISION, APPROVED));
    }

    @Test
    void theTaskListHoldsOnlyTheCallersOrganizationAndLegacyRequests() {
        Set<String> mine = Set.of(instA, instB, instLegacy);
        assertTrue(instancesSeenBy(ALICE_A).contains(instA));
        assertFalse(instancesSeenBy(ALICE_A).contains(instB), "another organization's task is absent");
        assertTrue(instancesSeenBy(ALICE_A).contains(instLegacy));
        assertTrue(instancesSeenBy(BOB_B).contains(instB));
        assertFalse(instancesSeenBy(BOB_B).contains(instA));
        assertEquals(Set.of(instLegacy), instancesSeenBy(CAROL_NONE).stream().filter(mine::contains).collect(Collectors.toSet()),
                "a user without an organization sees only requests with none");
        assertTrue(instancesSeenBy(SERVICE).containsAll(mine), "a service without an organization sees all");
        assertTrue(instancesSeenBy(null).containsAll(mine), "work with no caller is not limited");
    }

    @Test
    void theTotalCountAlsoExcludesOtherOrganizations() {
        long total = workflow.findTaskPage(KEY, null, TaskView.ALL, ALICE_A, 0, 1).total();
        assertEquals(instancesSeenBy(ALICE_A).size(), total);
        assertTrue(total < instancesSeenBy(SERVICE).size());
    }

    @Test
    void aRequestVariableCannotChooseTheOrganization() {
        String id = workflow.startProcessInstance(KEY, new StartProcessInstanceRequest("T", "s-x", CALLBACK_URL,
                Map.of(TaskCandidates.ORGANIZATION_VARIABLE, "org-b")), null, null).instanceId();
        assertNull(runtime.getVariable(id, TaskCandidates.ORGANIZATION_VARIABLE));
        assertEquals("org-a", runtime.getVariable(instA, TaskCandidates.ORGANIZATION_VARIABLE));
    }

    @Test
    void anotherOrganizationsTaskCannotBeClaimedCompletedCommentedOrReleased() {
        String taskB = taskOf(instB).taskId();
        assertThrows(NotFoundException.class, () -> workflow.claimTask(taskB, ALICE_A));
        assertThrows(NotFoundException.class, () -> workflow.completeTask(taskB, approve(), ALICE_A));
        assertThrows(NotFoundException.class, () -> workflow.addComment(taskB, "hello", ALICE_A));
        assertThrows(NotFoundException.class, () -> workflow.releaseTask(taskB, ALICE_A));
        assertThrows(NotFoundException.class, () -> workflow.reassignTask(taskB, "someone", ALICE_A));
        assertThrows(NotFoundException.class, () -> workflow.requireTaskVisible(taskB, ALICE_A));
        assertThrows(NotFoundException.class, () -> workflow.returnInstance(instB, "no", null, ALICE_A));
        assertEquals(1, workflow.findOpenTasksOfInstance(instB).size(), "nothing happened to it");
    }

    @Test
    void ownAndLegacyTasksCanBeWorked() {
        workflow.claimTask(taskOf(instA).taskId(), ALICE_A);
        assertEquals("alice", taskOf(instA).assignee());
        workflow.claimTask(taskOf(instLegacy).taskId(), ALICE_A);
        assertEquals("alice", taskOf(instLegacy).assignee());
    }

    @Test
    void aServiceActingInAnOrganizationIsLimitedToIt() {
        AuthPrincipal serviceInA = new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, List.of(), null, false, "org-a");
        assertFalse(instancesSeenBy(serviceInA).contains(instB));
        String taskB = taskOf(instB).taskId();
        assertThrows(NotFoundException.class, () -> workflow.completeTask(taskB, approve(), serviceInA));
        workflow.completeTask(taskB, approve(), SERVICE);
    }

    @Test
    void instanceTimelineAndReferenceLookupHideOtherOrganizations() {
        assertThrows(NotFoundException.class, () -> workflow.getInstance(instB, ALICE_A));
        assertEquals(instA, workflow.getInstance(instA, ALICE_A).instanceId());
        assertEquals(instLegacy, workflow.getInstance(instLegacy, ALICE_A).instanceId());
        assertThrows(NotFoundException.class, () -> timelines.timeline(instB, ALICE_A));
        assertEquals(instA, timelines.timeline(instA, ALICE_A).instanceId());
        assertEquals(instB, workflow.getInstance(instB, SERVICE).instanceId());

        String referenceB = String.valueOf(runtime.getVariable(instB, "reference"));
        assertThrows(NotFoundException.class, () -> workflow.findInstanceByReference(referenceB, ALICE_A));
        assertEquals(instB, workflow.findInstanceByReference(referenceB, BOB_B));
        assertEquals(instB, workflow.findInstanceByReference(referenceB));
        assertThrows(NotFoundException.class, () -> workflow.findInstanceByReference(referenceB, CAROL_NONE));
    }

    @Test
    void reportsCountOnlyTheCallersRequests() {
        Date from = new Date(System.currentTimeMillis() - 3_600_000);
        Date to = new Date(System.currentTimeMillis() + 3_600_000);
        long openForA = reports.report(from, to, KEY, ALICE_A).totals().openTasks();
        long openForService = reports.report(from, to, KEY, SERVICE).totals().openTasks();
        long openForNone = reports.report(from, to, KEY, CAROL_NONE).totals().openTasks();
        assertEquals(instancesSeenBy(ALICE_A).size(), openForA);
        assertEquals(instancesSeenBy(SERVICE).size(), openForService);
        assertTrue(openForNone < openForA && openForA < openForService);
    }

    @Test
    void changeRequestsAreStampedAndSeparated() {
        String type = "CFG_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        var forA = changeRequests.submit(change(type, "r-a"), ALICE_A).request();
        var forB = changeRequests.submit(change(type, "r-b"), BOB_B).request();
        var legacy = changeRequests.submit(change(type, "r-n"), CAROL_NONE).request();

        assertEquals(Set.of(forA.id(), legacy.id()), ids(changeRequests.list(null, type, null, false, false, 0, 50, ALICE_A).items()));
        assertEquals(Set.of(forB.id(), legacy.id()), ids(changeRequests.list(null, type, null, false, false, 0, 50, BOB_B).items()));
        assertEquals(Set.of(legacy.id()), ids(changeRequests.list(null, type, null, false, false, 0, 50, CAROL_NONE).items()));
        assertEquals(3, changeRequests.list(null, type, null, false, false, 0, 50, SERVICE).total());
        assertEquals(3, changeRequests.list(null, type, null, false, false, 0, 50, null).total());

        AuthPrincipal checkerA = new AuthPrincipal("chk", "ADMIN", List.of("ADMIN"), null, false, "org-a");
        assertThrows(NotFoundException.class, () -> changeRequests.get(forB.id(), ALICE_A));
        assertThrows(NotFoundException.class, () -> changeRequests.timeline(forB.id(), ALICE_A));
        assertThrows(NotFoundException.class, () -> changeRequests.withdraw(forB.id(), ALICE_A));
        assertThrows(NotFoundException.class, () -> changeRequests.approve(forB.id(), null, checkerA));
        assertEquals(forA.id(), changeRequests.get(forA.id(), ALICE_A).request().id());
        assertEquals(legacy.id(), changeRequests.get(legacy.id(), ALICE_A).request().id());
        assertEquals("org-a", runtime.getVariable(forA.instanceId(), TaskCandidates.ORGANIZATION_VARIABLE),
                "the review instance carries the maker's organization, so only that organization's checkers see its step");
        assertNull(runtime.getVariable(legacy.instanceId(), TaskCandidates.ORGANIZATION_VARIABLE));
    }

    private static Set<String> ids(List<ChangeRequestView> views) {
        return views.stream().map(ChangeRequestView::id).collect(Collectors.toSet());
    }

    private static SubmitChangeRequest change(String type, String subjectId) {
        ObjectMapper mapper = new ObjectMapper();
        return new SubmitChangeRequest(type, subjectId, "Raise base fare", null,
                mapper.createObjectNode().put("baseFare", 50), mapper.createObjectNode().put("baseFare", 60),
                "http://owner.test/internal/apply", null, null, null);
    }

    @Test
    void callbacksAreStampedFromTheirRequestAndFailedOnesAreSeparated() {
        workflow.completeTask(taskOf(instA).taskId(), approve(), SERVICE);
        workflow.completeTask(taskOf(instLegacy).taskId(), approve(), SERVICE);
        assertEquals("org-a", callbacks.findByInstance(instA).get(0).tenantId(), "stamped from the request that ended");
        assertNull(callbacks.findByInstance(instLegacy).get(0).tenantId());

        String failedA = failedRow("org-a");
        String failedB = failedRow("org-b");
        String failedNone = failedRow(null);
        Set<String> forA = failedIds(outbox.failed(200, ALICE_A));
        assertTrue(forA.contains(failedA) && forA.contains(failedNone) && !forA.contains(failedB));
        Set<String> forNone = failedIds(outbox.failed(200, CAROL_NONE));
        assertTrue(forNone.contains(failedNone) && !forNone.contains(failedA) && !forNone.contains(failedB));
        assertTrue(failedIds(outbox.failed(200, SERVICE)).containsAll(Set.of(failedA, failedB, failedNone)));
        assertTrue(failedIds(outbox.failed(200)).containsAll(Set.of(failedA, failedB, failedNone)));
    }

    private String failedRow(String tenant) {
        String id = UUID.randomUUID().toString();
        callbacks.insert(new CallbackRecord(id, "inst-" + id, "key-" + id, CALLBACK_URL, "{}", CallbackConstants.STATUS_FAILED,
                6, null, "gave up", new Date(), null, tenant));
        return id;
    }

    private static Set<String> failedIds(List<CallbackRecord> rows) {
        return rows.stream().map(CallbackRecord::id).collect(Collectors.toSet());
    }
}
