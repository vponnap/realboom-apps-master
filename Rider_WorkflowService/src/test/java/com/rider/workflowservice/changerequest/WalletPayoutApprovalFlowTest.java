package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.notification.NotificationEvents;
import com.rider.workflowservice.security.AuthPrincipal;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.UserTask;
import org.flowable.common.engine.impl.util.io.InputStreamSource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The bundled wallet-payout-approval flow (docs/FRANCHISE_PLAN.md step 9): deployed at start-up, valid, reviewed by
 * WALLET_APPROVER, submittable by an agent or franchise owner (the maker), never decided by the maker, and an approval tells
 * the wallet's apply endpoint.
 */
@SpringBootTest(properties = {
        "workflow.change-requests.apply-max-attempts=3",
        "workflow.change-requests.apply-interval-ms=1000"})
@Import(ChangeRequestIntegrationTest.FakeOwnerConfig.class)
class WalletPayoutApprovalFlowTest {

    @org.springframework.boot.test.mock.mockito.MockBean
    private com.rider.workflowservice.service.UamUserDirectory uamUserDirectoryStandIn;

    private static final String FLOW = "wallet-payout-approval";
    private static final String CALLBACK = "http://wallet.test/api/v1/wallet/internal/payouts/approvals/apply";
    private static final AuthPrincipal AGENT = new AuthPrincipal("agent-1", "AGENT", List.of("AGENT"));
    private static final AuthPrincipal FRANCHISE_OWNER = new AuthPrincipal("owner-1", "FRANCHISE_OWNER", List.of("FRANCHISE_OWNER"));
    private static final AuthPrincipal APPROVER = new AuthPrincipal("fin-1", "WALLET_APPROVER", List.of("WALLET_APPROVER"));
    private static final AuthPrincipal OUTSIDER = new AuthPrincipal("ops-1", "ADMIN", List.of("ADMIN"));

    @Autowired
    private RepositoryService repository;
    @Autowired
    private ChangeRequestService service;
    @Autowired
    private ChangeRequestIntegrationTest.FakeOwner owner;

    @BeforeEach
    void reset() {
        owner.reset();
    }

    private static BpmnModel model() throws Exception {
        try (InputStream in = new ClassPathResource("processes/wallet-payout-approval.bpmn20.xml").getInputStream()) {
            return new BpmnXMLConverter().convertToBpmnModel(new InputStreamSource(new java.io.ByteArrayInputStream(in.readAllBytes())),
                    true, true);
        }
    }

    private SubmitChangeRequest payout(String payoutId) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        return new SubmitChangeRequest("WALLET_EARNINGS_PAYOUT", payoutId, "Payout 500.00 BESTRIDE", "Agent earnings payout",
                mapper.readTree("{\"status\":\"PENDING_APPROVAL\"}"), mapper.readTree("{\"status\":\"APPROVED\",\"amount\":\"500.00\"}"),
                CALLBACK, FLOW, null, null);
    }

    @Test
    void theBundledFlowIsDeployedAtStartUp() {
        ProcessDefinition latest = repository.createProcessDefinitionQuery().processDefinitionKey(FLOW).latestVersion().singleResult();
        assertNotNull(latest);
        assertEquals("Wallet payout approval", latest.getName());

    }

    @Test
    void theReviewIsOfferedToWalletApproversAndTheEndsStateTheirOutcome() throws Exception {
        BpmnModel model = model();
        UserTask review = (UserTask) model.getMainProcess().getFlowElement("reviewChange");
        assertEquals(List.of("WALLET_APPROVER"), review.getCandidateGroups());
        assertEquals("APPROVED", ((EndEvent) model.getMainProcess().getFlowElement("endApproved"))
                .getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_OUTCOME));
        assertEquals("REJECTED", ((EndEvent) model.getMainProcess().getFlowElement("endRejected"))
                .getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE, NotificationEvents.ATTR_OUTCOME));
    }

    @Test
    void anAgentSubmitsAWalletApproverApprovesAndTheWalletIsTold() throws Exception {
        String payoutId = UUID.randomUUID().toString();
        ChangeRequestDetail submitted = service.submit(payout(payoutId), AGENT);
        String id = submitted.request().id();
        assertEquals(ChangeRequestStatus.PENDING, submitted.request().status());

        assertThrows(ForbiddenException.class, () -> service.approve(id, null, AGENT), "the requester never decides");
        assertThrows(ForbiddenException.class, () -> service.approve(id, null, OUTSIDER), "only the step's reviewers decide");

        ChangeRequestDetail done = service.approve(id, "paid out", APPROVER);

        assertEquals(ChangeRequestStatus.APPLIED, done.request().status());
        List<ApplyPayload> calls = owner.callsOf(id);
        assertEquals(1, calls.size());
        assertEquals("WALLET_EARNINGS_PAYOUT", calls.get(0).subjectType());
        assertEquals(payoutId, calls.get(0).subjectId());
        assertEquals(CALLBACK, owner.urls.get(owner.calls.indexOf(calls.get(0))));
    }

    @Test
    void aFranchiseOwnersPayoutCanBeRejectedWithoutTellingTheWalletToPay() throws Exception {
        String id = service.submit(payout(UUID.randomUUID().toString()), FRANCHISE_OWNER).request().id();

        ChangeRequestDetail done = service.reject(id, "bank details missing", APPROVER);

        assertEquals(ChangeRequestStatus.REJECTED, done.request().status());
        assertEquals(0, owner.callsFor(id));
    }
}
