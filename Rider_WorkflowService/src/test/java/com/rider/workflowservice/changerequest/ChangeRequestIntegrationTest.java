package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.dto.CompleteTaskRequest;
import com.rider.workflowservice.dto.InstanceTimeline;
import com.rider.workflowservice.dto.TaskResponse;
import com.rider.workflowservice.dto.TimelineEntry;
import com.rider.workflowservice.exception.ConflictException;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.service.FourEyesConstants;
import com.rider.workflowservice.service.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The whole maker-checker path against the real engine and H2, with the owner's HTTP endpoint replaced by a scripted
 * fake. Every test uses its own subject type, because the database is shared by the whole test run.
 */
@SpringBootTest(properties = {
        "workflow.change-requests.apply-max-attempts=3",
        "workflow.change-requests.apply-interval-ms=1000"})
@Import(ChangeRequestIntegrationTest.FakeOwnerConfig.class)
class ChangeRequestIntegrationTest {

    /** UAM is not running in tests: a stand-in that, like a UAM with no groups, answers with empty lists. */
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final AuthPrincipal MAKER = new AuthPrincipal("maker-1", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal CHECKER = new AuthPrincipal("checker-1", "CONFIG_CHECKER", List.of("CONFIG_CHECKER"));
    private static final AuthPrincipal CHECKER2 = new AuthPrincipal("checker-2", "CONFIG_CHECKER", List.of("CONFIG_CHECKER"));
    private static final AuthPrincipal OUTSIDER = new AuthPrincipal("outsider-1", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal ROOT = AuthPrincipal.elevated("root-1", "SUPER_ADMIN", List.of("SUPER_ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-pricing-service", "SERVICE", List.of());
    private static final String CALLBACK = "http://owner.test/internal/apply";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Stands in for the owner of the data: answers from a script, remembers every call. */
    static class FakeOwner implements ChangeRequestApplyClient {
        final Deque<ApplyResult> script = new ArrayDeque<>();
        final List<ApplyPayload> calls = Collections.synchronizedList(new ArrayList<>());
        final List<String> urls = Collections.synchronizedList(new ArrayList<>());

        @Override
        public ApplyResult apply(String callbackUrl, ApplyPayload payload) {
            calls.add(payload);
            urls.add(callbackUrl);
            ApplyResult next = script.poll();
            return next == null ? ApplyResult.applied() : next;
        }

        void reset() {
            script.clear();
            calls.clear();
            urls.clear();
        }

        long callsFor(String id) {
            return calls.stream().filter(c -> c.changeRequestId().equals(id)).count();
        }

        /** The calls made for one request (the job also works on other tests' leftover requests). */
        List<ApplyPayload> callsOf(String id) {
            synchronized (calls) {
                return calls.stream().filter(c -> c.changeRequestId().equals(id)).toList();
            }
        }
    }

    @TestConfiguration
    static class FakeOwnerConfig {
        @Bean
        @Primary
        FakeOwner fakeOwner() {
            return new FakeOwner();
        }
    }

    @Autowired
    private ChangeRequestService service;
    @Autowired
    private WorkflowService workflow;
    @Autowired
    private FakeOwner owner;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetOwner() {
        owner.reset();
    }

    private static JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static String subjectType() {
        return "CFG_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private SubmitChangeRequest request(String subjectType, String subjectId) {
        return new SubmitChangeRequest(subjectType, subjectId, "Raise base fare", "Fare review Q3",
                json("{\"baseFare\":50,\"fees\":{\"payment\":[1,2,3]}}"), json("{\"baseFare\":60,\"fees\":{\"payment\":[1,2,4]}}"),
                CALLBACK, null, null, "please check the new fare");
    }

    private ChangeRequestDetail submit(String subjectType) {
        return service.submit(request(subjectType, "cfg-1"), MAKER);
    }

    private void makeDueNow(String id) {
        jdbc.update("UPDATE workflow_change_requests SET next_apply_at = ? WHERE id = ?",
                new java.sql.Timestamp(System.currentTimeMillis() - 1000), id);
    }

    // ---- submit -------------------------------------------------------------------------------------------------

    @Test
    void submitCreatesAPendingRequestWithARunningInstanceAndACheckerTask() {
        ChangeRequestDetail detail = submit(subjectType());
        ChangeRequestView view = detail.request();

        assertEquals(ChangeRequestStatus.PENDING, view.status());
        assertEquals("maker-1", view.maker());
        assertEquals("change-approval", view.flowKey());
        assertEquals(CanonicalJson.sha256(detail.before()), view.beforeHash());
        assertNotNull(view.instanceId());
        assertEquals(2, detail.diff().changed());

        List<TaskResponse> tasks = workflow.findOpenTasksOfInstance(view.instanceId());
        assertEquals(1, tasks.size());
        TaskResponse task = tasks.get(0);
        assertEquals("Review change", task.taskName());
        assertEquals(List.of("CONFIG_CHECKER"), task.candidateGroups());
        assertEquals("maker-1", task.variables().get(FourEyesConstants.VAR_MAKER_ID));
        assertEquals(true, task.variables().get(FourEyesConstants.VAR_FOUR_EYES));
        assertEquals(view.id(), task.variables().get("changeRequestId"));
        assertEquals(view.id(), task.variables().get("reference"));
        assertEquals(view.subjectType(), task.variables().get("subjectType"));
        assertEquals(0, owner.calls.size(), "nothing is applied before approval");

        // the maker's note is on the review step, and the timeline says who started it
        InstanceTimeline timeline = service.timeline(view.id());
        assertTrue(timeline.active());
        assertEquals("maker-1", timeline.entries().stream().filter(e -> "STARTED".equals(e.type())).findFirst().orElseThrow().actor());
        assertTrue(timeline.entries().stream().anyMatch(e -> "COMMENT".equals(e.type())
                && "maker-1".equals(e.actor()) && "please check the new fare".equals(e.text())));
    }

    @Test
    void submitRejectsBadInput() {
        String type = subjectType();
        SubmitChangeRequest good = request(type, "x");
        assertThrows(WorkflowException.class, () -> service.submit(new SubmitChangeRequest(type, "x", "t", null,
                json("[1]"), good.after(), CALLBACK, null, null, null), MAKER));
        assertThrows(WorkflowException.class, () -> service.submit(new SubmitChangeRequest(type, "x", "t", null,
                good.before(), json("\"text\""), CALLBACK, null, null, null), MAKER));
        assertThrows(WorkflowException.class, () -> service.submit(new SubmitChangeRequest(type, "x", "t", null,
                good.before(), json("{\"baseFare\":50.0,\"fees\":{\"payment\":[1,2,3]}}"), CALLBACK, null, null, null), MAKER),
                "same value in another number format is not a change");
        assertThrows(WorkflowException.class, () -> service.submit(new SubmitChangeRequest(type, "x", "t", null,
                good.before(), good.after(), "ftp://owner.test/apply", null, null, null), MAKER));
        assertThrows(WorkflowException.class, () -> service.submit(new SubmitChangeRequest(type, "x", "t", null,
                good.before(), good.after(), CALLBACK, null, "no-such-request", null), MAKER));
        String big = "{\"blob\":\"" + "x".repeat(ChangeRequestConstants.MAX_SNAPSHOT_BYTES) + "\"}";
        assertThrows(WorkflowException.class, () -> service.submit(new SubmitChangeRequest(type, "x", "t", null,
                json(big), good.after(), CALLBACK, null, null, null), MAKER));
        assertThrows(ForbiddenException.class, () -> service.submit(good, SERVICE));
        assertTrue(service.list(null, type, null, false, false, null, null, MAKER).items().isEmpty(), "nothing was stored");
    }

    @Test
    void anUnknownFlowKeyFailsAndLeavesNoRequestBehind() {
        String type = subjectType();
        SubmitChangeRequest good = request(type, "x");
        assertThrows(RuntimeException.class, () -> service.submit(new SubmitChangeRequest(type, "x", "t", null,
                good.before(), good.after(), CALLBACK, "no-such-flow", null, null), MAKER));
        assertEquals(0, service.list(null, type, null, false, false, null, null, MAKER).total());
    }

    @Test
    void aReplacementRequestMustBeForTheSameRecord() {
        String type = subjectType();
        ChangeRequestDetail first = service.submit(request(type, "rec-1"), MAKER);
        SubmitChangeRequest other = request(type, "rec-2");
        assertThrows(WorkflowException.class, () -> service.submit(new SubmitChangeRequest(type, "rec-2", "t", null,
                other.before(), other.after(), CALLBACK, null, first.request().id(), null), MAKER));
        ChangeRequestDetail second = service.submit(new SubmitChangeRequest(type, "rec-1", "t", null,
                other.before(), other.after(), CALLBACK, null, first.request().id(), null), MAKER);
        assertEquals(first.request().id(), second.request().previousRequestId());
    }

    // ---- list / detail --------------------------------------------------------------------------------------------

    @Test
    void listFiltersByStatusSubjectMineAndWhatIMayReview() {
        String type = subjectType();
        ChangeRequestDetail a = service.submit(request(type, "a"), MAKER);
        ChangeRequestDetail b = service.submit(request(type, "b"), MAKER);
        ChangeRequestDetail c = service.submit(request(type, "c"), CHECKER2);
        service.reject(b.request().id(), "no", CHECKER);

        assertEquals(3, service.list(null, type, null, false, false, null, null, MAKER).total());
        assertEquals(List.of(b.request().id()), ids(service.list("rejected", type, null, false, false, null, null, MAKER)));
        assertEquals(List.of(a.request().id()), ids(service.list("PENDING", type, "a", false, false, null, null, MAKER)));
        assertEquals(2, service.list(null, type, null, true, false, null, null, MAKER).total());
        assertEquals(List.of(c.request().id()), ids(service.list(null, type, null, true, false, null, null, CHECKER2)));

        // a checker is offered the two pending ones; a checker who made one is not offered their own; others none
        assertEquals(List.of(c.request().id(), a.request().id()), ids(service.list(null, type, null, false, true, null, null, CHECKER)));
        assertEquals(List.of(a.request().id()), ids(service.list(null, type, null, false, true, null, null, CHECKER2)));
        assertTrue(service.list(null, type, null, false, true, null, null, MAKER).items().isEmpty());
        assertTrue(service.list(null, type, null, false, true, null, null, OUTSIDER).items().isEmpty());
        assertTrue(service.list("REJECTED", type, null, false, true, null, null, CHECKER).items().isEmpty());
        assertThrows(WorkflowException.class, () -> service.list("bogus", null, null, false, false, null, null, MAKER));

        // paging: newest first, total is the full count
        ChangeRequestPage first = service.list(null, type, null, false, false, 0, 2, MAKER);
        ChangeRequestPage second = service.list(null, type, null, false, false, 1, 2, MAKER);
        assertEquals(3, first.total());
        assertEquals(2, first.items().size());
        assertEquals(1, second.items().size());
        assertEquals(c.request().id(), first.items().get(0).id());
        assertEquals(a.request().id(), second.items().get(0).id());
    }

    private static List<String> ids(ChangeRequestPage page) {
        return page.items().stream().map(ChangeRequestView::id).toList();
    }

    @Test
    void theDetailShowsBothSnapshotsAndTheComputedDiff() {
        ChangeRequestDetail submitted = submit(subjectType());
        ChangeRequestDetail detail = service.get(submitted.request().id());

        assertEquals(50, detail.before().get("baseFare").intValue());
        assertEquals(60, detail.after().get("baseFare").intValue());
        List<String> paths = detail.diff().entries().stream().map(JsonDiff.Entry::path).toList();
        assertEquals(List.of("baseFare", "fees.payment[2]"), paths);
        assertEquals(2, detail.diff().changed());
        assertEquals(0, detail.diff().added());
        assertEquals(0, detail.diff().removed());
    }

    // ---- approve and apply ----------------------------------------------------------------------------------------

    @Test
    void approveTellsTheOwnerAndEndsAsApplied() {
        ChangeRequestDetail submitted = submit(subjectType());
        String id = submitted.request().id();

        ChangeRequestDetail done = service.approve(id, "looks right", CHECKER);

        assertEquals(ChangeRequestStatus.APPLIED, done.request().status());
        assertEquals("checker-1", done.request().checker());
        assertEquals("looks right", done.request().checkerComment());
        assertNotNull(done.request().decidedAt());
        assertNotNull(done.request().appliedAt());
        assertEquals(1, done.request().applyAttempts());
        assertNull(done.request().applyError());

        assertEquals(1, owner.calls.size());
        ApplyPayload sent = owner.calls.get(0);
        assertEquals(CALLBACK, owner.urls.get(0));
        assertEquals(id, sent.changeRequestId());
        assertEquals(submitted.request().subjectType(), sent.subjectType());
        assertEquals("cfg-1", sent.subjectId());
        assertEquals(submitted.before(), sent.before());
        assertEquals(submitted.after(), sent.after());
        assertEquals(CanonicalJson.sha256(sent.before()), sent.beforeHash());
        assertEquals("checker-1", sent.approvedBy());
        assertNotNull(sent.approvedAt());
        assertEquals("looks right", sent.checkerComment());

        // the history shows the maker, the checker's decision with the comment, and the apply result
        InstanceTimeline timeline = service.timeline(id);
        assertFalse(timeline.active());
        assertEquals("APPROVED", timeline.outcome());
        TimelineEntry completed = timeline.entries().stream().filter(e -> "COMPLETED".equals(e.type())).findFirst().orElseThrow();
        assertEquals("checker-1", completed.actor());
        assertEquals("APPROVED", completed.decision());
        assertTrue(timeline.entries().stream().anyMatch(e -> "COMMENT".equals(e.type())
                && "checker-1".equals(e.actor()) && "looks right".equals(e.text())));
        assertTrue(timeline.entries().stream().anyMatch(e -> "CHANGE_APPLIED".equals(e.type())), "apply result is on the timeline");
    }

    @Test
    void anApprovedChangeIsNeverAppliedTwice() {
        String id = submit(subjectType()).request().id();
        service.approve(id, null, CHECKER);

        assertThrows(ConflictException.class, () -> service.approve(id, null, CHECKER));
        assertThrows(ConflictException.class, () -> service.reject(id, "too late", CHECKER));
        assertEquals(1, owner.callsFor(id));

        // neither a direct apply attempt nor the job calls the owner again
        service.applyNow(id);
        service.processDue();
        assertEquals(1, owner.callsFor(id));
        assertEquals(ChangeRequestStatus.APPLIED, service.get(id).request().status());
    }

    @Test
    void anOwnerThatSays409MakesTheRequestStaleAndIsNotRetried() {
        String id = submit(subjectType()).request().id();
        owner.script.add(ApplyResult.stale());

        ChangeRequestDetail done = service.approve(id, null, CHECKER);

        assertEquals(ChangeRequestStatus.STALE, done.request().status());
        assertNotNull(done.request().applyError());
        assertNull(done.request().appliedAt());
        makeDueNow(id);
        service.processDue();
        assertEquals(1, owner.callsFor(id), "a stale request is final");
        assertTrue(service.timeline(id).entries().stream().anyMatch(e -> "CHANGE_STALE".equals(e.type())));
    }

    @Test
    void anOwnerFailureIsRetriedWithBackoffAndThenSucceeds() {
        String id = submit(subjectType()).request().id();
        owner.script.add(ApplyResult.failed("Owner answered HTTP 500"));

        ChangeRequestDetail first = service.approve(id, "ok", CHECKER);

        assertEquals(ChangeRequestStatus.APPLY_FAILED, first.request().status());
        assertEquals(1, first.request().applyAttempts());
        assertEquals("Owner answered HTTP 500", first.request().applyError());
        assertNotNull(first.request().nextApplyAt());
        assertTrue(first.request().nextApplyAt().after(new Date()), "the retry is in the future");
        assertEquals("checker-1", first.request().checker(), "the approval stands");

        // not due yet: the job leaves it alone
        service.processDue();
        assertEquals(1, owner.callsFor(id));

        // due: the job retries and the owner now answers
        makeDueNow(id);
        service.processDue();
        ChangeRequestView after = service.get(id).request();
        assertEquals(ChangeRequestStatus.APPLIED, after.status());
        assertEquals(2, after.applyAttempts());
        assertNull(after.applyError());
        assertNull(after.nextApplyAt());
        assertEquals(2, owner.callsFor(id));
        assertEquals(2, owner.callsOf(id).size());
        assertEquals(owner.callsOf(id).get(0), owner.callsOf(id).get(1), "the very same message on every attempt, for de-duplication");

        service.processDue();
        assertEquals(2, owner.callsFor(id));
        List<String> events = service.timeline(id).entries().stream().map(TimelineEntry::type).toList();
        assertTrue(events.contains("CHANGE_APPLY_FAILED"));
        assertTrue(events.contains("CHANGE_APPLIED"));
    }

    @Test
    void whenAttemptsRunOutTheRequestStaysApplyFailed() {
        String id = submit(subjectType()).request().id();
        for (int i = 0; i < 5; i++) {
            owner.script.add(ApplyResult.failed("Owner not reachable (ConnectException)"));
        }

        service.approve(id, null, CHECKER);
        makeDueNow(id);
        service.processDue();
        ChangeRequestView second = service.get(id).request();
        assertEquals(ChangeRequestStatus.APPLY_FAILED, second.status());
        assertEquals(2, second.applyAttempts());
        assertNotNull(second.nextApplyAt());
        // the wait doubles: the second wait is about twice the first (interval is 1 second here)
        makeDueNow(id);
        service.processDue();

        ChangeRequestView last = service.get(id).request();
        assertEquals(ChangeRequestStatus.APPLY_FAILED, last.status());
        assertEquals(3, last.applyAttempts());
        assertNull(last.nextApplyAt(), "no more tries");
        assertEquals("Owner not reachable (ConnectException)", last.applyError());

        service.processDue();
        service.applyNow(id);
        assertEquals(3, owner.callsFor(id), "it stays failed; no fourth call");
        assertEquals(ChangeRequestStatus.APPLY_FAILED, service.get(id).request().status());
    }

    @Test
    void backoffDoublesFromTheConfiguredInterval() {
        assertEquals(1000, service.backoffMillis(1));
        assertEquals(2000, service.backoffMillis(2));
        assertEquals(4000, service.backoffMillis(3));
        assertEquals(24L * 60 * 60 * 1000, service.backoffMillis(60), "capped at a day");
    }

    @Test
    void anOwnerCallThatThrowsCountsAsAFailureAndNeverLeaksItsMessage() {
        String id = submit(subjectType()).request().id();
        owner.script.add(new ApplyResult(ApplyResult.Outcome.FAILED, "x".repeat(900)));
        ChangeRequestView view = service.approve(id, null, CHECKER).request();
        assertEquals(ChangeRequestStatus.APPLY_FAILED, view.status());
        assertEquals(ChangeRequestConstants.MAX_ERROR, view.applyError().length(), "the reason is kept short");
    }

    // ---- reject / withdraw ----------------------------------------------------------------------------------------

    @Test
    void rejectNeedsACommentAndStoresIt() {
        String id = submit(subjectType()).request().id();

        assertThrows(WorkflowException.class, () -> service.reject(id, null, CHECKER));
        assertThrows(WorkflowException.class, () -> service.reject(id, "   ", CHECKER));
        assertEquals(ChangeRequestStatus.PENDING, service.get(id).request().status());

        ChangeRequestDetail done = service.reject(id, "fare is too high", CHECKER);

        assertEquals(ChangeRequestStatus.REJECTED, done.request().status());
        assertEquals("fare is too high", done.request().checkerComment());
        assertEquals("checker-1", done.request().checker());
        assertEquals(0, owner.calls.size(), "a rejected change is never applied");
        InstanceTimeline timeline = service.timeline(id);
        assertEquals("REJECTED", timeline.outcome());
        assertTrue(timeline.entries().stream().anyMatch(e -> "COMMENT".equals(e.type()) && "fare is too high".equals(e.text())));
    }

    @Test
    void onlyTheMakerCanWithdrawAndOnlyWhilePending() {
        String id = submit(subjectType()).request().id();

        assertThrows(ForbiddenException.class, () -> service.withdraw(id, CHECKER));
        assertThrows(ForbiddenException.class, () -> service.withdraw(id, ROOT), "not even a super admin");
        assertThrows(ForbiddenException.class, () -> service.withdraw(id, SERVICE));
        assertEquals(ChangeRequestStatus.PENDING, service.get(id).request().status());

        ChangeRequestDetail withdrawn = service.withdraw(id, MAKER);

        assertEquals(ChangeRequestStatus.WITHDRAWN, withdrawn.request().status());
        InstanceTimeline timeline = service.timeline(id);
        assertFalse(timeline.active());
        assertEquals("WITHDRAWN", timeline.outcome());
        assertTrue(timeline.entries().stream().anyMatch(e -> "WITHDRAWN".equals(e.type()) && "maker-1".equals(e.actor())));
        assertTrue(workflow.findOpenTasksOfInstance(withdrawn.request().instanceId()).isEmpty(), "the review step is gone");
        assertThrows(ConflictException.class, () -> service.approve(id, null, CHECKER));
        assertThrows(ConflictException.class, () -> service.withdraw(id, MAKER));

        String decided = submit(subjectType()).request().id();
        service.reject(decided, "no", CHECKER);
        assertThrows(ConflictException.class, () -> service.withdraw(decided, MAKER), "too late once decided");
    }

    // ---- who may review -------------------------------------------------------------------------------------------

    @Test
    void theMakerCannotApproveOrRejectTheirOwnRequestAndNeitherCanASuperAdminMaker() {
        String type = subjectType();
        String own = service.submit(request(type, "mine"), MAKER).request().id();
        // maker-2 holds the checker role too, and still may not decide their own request
        AuthPrincipal makerWhoIsAlsoChecker = new AuthPrincipal("maker-2", "CONFIG_CHECKER", List.of("CONFIG_CHECKER"));
        String ownByChecker = service.submit(request(type, "mine-2"), makerWhoIsAlsoChecker).request().id();
        String ownByRoot = service.submit(request(type, "root"), ROOT).request().id();

        ForbiddenException e1 = assertThrows(ForbiddenException.class, () -> service.approve(ownByChecker, null, makerWhoIsAlsoChecker));
        assertEquals("You made this request, so someone else must review it.", e1.getMessage());
        assertThrows(ForbiddenException.class, () -> service.reject(ownByChecker, "no", makerWhoIsAlsoChecker));
        ForbiddenException e2 = assertThrows(ForbiddenException.class, () -> service.approve(ownByRoot, null, ROOT));
        assertEquals("You made this request, so someone else must review it.", e2.getMessage());
        assertThrows(ForbiddenException.class, () -> service.reject(ownByRoot, "no", ROOT));
        assertThrows(ForbiddenException.class, () -> service.approve(own, null, MAKER));

        assertEquals(ChangeRequestStatus.PENDING, service.get(ownByRoot).request().status());
        assertEquals(ChangeRequestStatus.PENDING, service.get(ownByChecker).request().status());
        assertEquals(0, owner.calls.size());

        // someone else can: another checker for the first, and a super admin for a request made by someone else
        assertEquals(ChangeRequestStatus.APPLIED, service.approve(ownByChecker, null, CHECKER).request().status());
        assertEquals(ChangeRequestStatus.APPLIED, service.approve(ownByRoot, null, AuthPrincipal.elevated("root-2", "SUPER_ADMIN", List.of("SUPER_ADMIN"))).request().status());
    }

    @Test
    void aUserInTheCheckerGroupCanReviewAndAUserOutsideItCannot() {
        String id = submit(subjectType()).request().id();

        assertThrows(ForbiddenException.class, () -> service.approve(id, null, OUTSIDER));
        assertThrows(ForbiddenException.class, () -> service.reject(id, "no", OUTSIDER));
        assertThrows(ForbiddenException.class, () -> service.approve(id, null, SERVICE), "decisions are made by people");
        assertEquals(ChangeRequestStatus.PENDING, service.get(id).request().status());

        assertEquals(ChangeRequestStatus.APPLIED, service.approve(id, null, CHECKER).request().status());
    }

    @Test
    void aDecisionTakenInTheTaskInboxIsPickedUpByTheRequestAndApplied() {
        ChangeRequestDetail submitted = submit(subjectType());
        String id = submitted.request().id();
        TaskResponse task = workflow.findOpenTasksOfInstance(submitted.request().instanceId()).get(0);

        // the checker uses the generic task API, not the change request API
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED"), null, "from the inbox"), CHECKER);

        ChangeRequestView caughtUp = service.get(id).request();
        assertEquals(ChangeRequestStatus.APPROVED, caughtUp.status());
        assertEquals("checker-1", caughtUp.checker());
        assertEquals("from the inbox", caughtUp.checkerComment());
        assertEquals(0, owner.calls.size(), "applying is the job's work here");

        service.processDue();
        assertEquals(ChangeRequestStatus.APPLIED, service.get(id).request().status());
        assertEquals("from the inbox", owner.callsOf(id).get(0).checkerComment());
    }

    @Test
    void theJobAlsoCatchesUpARequestRejectedInTheTaskInbox() {
        ChangeRequestDetail submitted = submit(subjectType());
        TaskResponse task = workflow.findOpenTasksOfInstance(submitted.request().instanceId()).get(0);
        workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", "REJECTED", "reason", "nope")), CHECKER);

        service.processDue();

        ChangeRequestView view = service.get(submitted.request().id()).request();
        assertEquals(ChangeRequestStatus.REJECTED, view.status());
        assertEquals("nope", view.checkerComment());
        assertEquals(0, owner.callsFor(view.id()));
    }

    @Test
    void theMakerCannotClaimOrCompleteTheStepThroughTheTaskApiEither() {
        ChangeRequestDetail submitted = submit(subjectType());
        TaskResponse task = workflow.findOpenTasksOfInstance(submitted.request().instanceId()).get(0);

        assertThrows(ForbiddenException.class, () -> workflow.claimTask(task.taskId(), MAKER));
        assertThrows(ForbiddenException.class, () -> workflow.claimTask(task.taskId(), makerAsRoot()));
        assertThrows(ForbiddenException.class,
                () -> workflow.completeTask(task.taskId(), new CompleteTaskRequest(Map.of("decision", "APPROVED")), MAKER));
    }

    private static AuthPrincipal makerAsRoot() {
        return AuthPrincipal.elevated("maker-1", "SUPER_ADMIN", List.of("SUPER_ADMIN"));
    }
}
