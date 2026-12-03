package com.railcab.wallet.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.port.ApprovalWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ApprovalUseCaseTest {
    private final ApprovalWorkflow workflow = mock(ApprovalWorkflow.class);
    private final AdminLedgerUseCase ledger = mock(AdminLedgerUseCase.class);
    private final ApprovalSigner signer = new ApprovalSigner("test-secret");
    private final ObjectMapper json = new ObjectMapper();
    private final CallerIdentity admin = new CallerIdentity("admin1", "ADMIN", List.of("ADMIN"), null, "t1", false);
    private ApprovalUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new ApprovalUseCase(workflow, ledger, new ApprovalPolicy(new BigDecimal("1000")), signer, json,
                "http://wallet:8080/", "wallet-approval");
        when(workflow.submit(any(), any())).thenReturn(new ApprovalWorkflow.Submitted("cr1", "PENDING"));
    }

    @Test
    void largeGrantIsSentForApprovalAndNothingIsPosted() {
        var out = useCase.requestGrant(admin, "tok", new WalletCommands.Grant("u1", new BigDecimal("5000"), "MATRI", "bonus"));
        assertEquals("cr1", out.changeRequestId());
        ArgumentCaptor<ApprovalWorkflow.Submission> s = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(workflow).submit(s.capture(), eq("tok"));
        assertEquals("wallet-approval", s.getValue().flowKey());
        assertEquals("http://wallet:8080/api/v1/wallet/internal/change-requests/apply", s.getValue().callbackUrl());
        verifyNoInteractions(ledger);
    }

    @Test
    void smallAmountDoesNotNeedApproval() {
        assertThrows(WalletDomainException.class,
                () -> useCase.requestGrant(admin, "tok", new WalletCommands.Grant("u1", new BigDecimal("10"), "MATRI", "x")));
        verifyNoInteractions(workflow);
    }

    @Test
    void approvedRequestIsPostedOnceKeyedByTheChangeRequest() throws Exception {
        useCase.requestGrant(admin, "tok", new WalletCommands.Grant("u1", new BigDecimal("5000"), "MATRI", "bonus"));
        ArgumentCaptor<ApprovalWorkflow.Submission> s = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(workflow).submit(s.capture(), any());
        String body = json.writeValueAsString(Map.of("changeRequestId", "cr1", "approvedBy", "checker", "after", s.getValue().after()));
        useCase.apply(body);
        ArgumentCaptor<CallerIdentity> actor = ArgumentCaptor.forClass(CallerIdentity.class);
        verify(ledger).grant(actor.capture(), eq("cr-" + s.getValue().after().get("requestKey")), eq("cr1"), any(WalletCommands.Grant.class), eq(true));
        assertEquals("t1", actor.getValue().tenantId());
    }

    @Test
    void tamperedRequestIsRefused() throws Exception {
        useCase.requestGrant(admin, "tok", new WalletCommands.Grant("u1", new BigDecimal("5000"), "MATRI", "bonus"));
        ArgumentCaptor<ApprovalWorkflow.Submission> s = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(workflow).submit(s.capture(), any());
        Map<String, Object> after = new java.util.LinkedHashMap<>(s.getValue().after());
        after.put("amount", "999999");
        String body = json.writeValueAsString(Map.of("changeRequestId", "cr1", "after", after));
        var e = assertThrows(WalletDomainException.class, () -> useCase.apply(body));
        assertEquals(WalletErrorCode.FORBIDDEN, e.errorCode());
        verifyNoInteractions(ledger);
    }

    @Test
    void forgedRequestWithoutSignatureIsRefused() throws Exception {
        String body = json.writeValueAsString(Map.of("changeRequestId", "x", "after", Map.of("action", "GRANT")));
        assertThrows(WalletDomainException.class, () -> useCase.apply(body));
        verifyNoInteractions(ledger);
    }

    @Test
    void aTargetThatWasNotSignedIsRefused() throws Exception {
        useCase.requestGrant(admin, "tok", new WalletCommands.Grant("u1", new BigDecimal("5000"), "MATRI", "bonus"));
        ArgumentCaptor<ApprovalWorkflow.Submission> s = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(workflow).submit(s.capture(), any());
        Map<String, Object> after = new java.util.LinkedHashMap<>(s.getValue().after());
        after.put("userId", "accomplice");
        String body = json.writeValueAsString(Map.of("changeRequestId", "cr1", "after", after));
        var e = assertThrows(WalletDomainException.class, () -> useCase.apply(body));
        assertEquals(WalletErrorCode.FORBIDDEN, e.errorCode());
        verifyNoInteractions(ledger);
    }

    @Test
    void theSameSignedRequestCarriedByAnotherChangeRequestUsesTheSamePostingKey() throws Exception {
        useCase.requestGrant(admin, "tok", new WalletCommands.Grant("u1", new BigDecimal("5000"), "MATRI", "bonus"));
        ArgumentCaptor<ApprovalWorkflow.Submission> s = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(workflow).submit(s.capture(), any());
        for (String id : List.of("cr1", "cr2")) {
            useCase.apply(json.writeValueAsString(Map.of("changeRequestId", id, "after", s.getValue().after())));
        }
        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(ledger, times(2)).grant(any(), keys.capture(), any(), any(WalletCommands.Grant.class), eq(true));
        assertEquals(keys.getAllValues().get(0), keys.getAllValues().get(1));
    }
}
