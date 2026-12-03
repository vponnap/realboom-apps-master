package com.matrimonial.api.service.franchise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.matrimonial.api.config.UamAuthProperties;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** What matrimony tells the attribution owner, under its application code; never failing the request that triggered it. */
class FranchiseAttributionServiceTest {

    private FranchiseAttributionClient client;
    private FranchiseAttributionService service;

    @BeforeEach
    void setUp() {
        client = mock(FranchiseAttributionClient.class);
        UamAuthProperties uamAuth = mock(UamAuthProperties.class);
        when(uamAuth.primaryApplicationCode()).thenReturn("PASUPU_KUMKUMA_MATRIMONY_APP");
        service = new FranchiseAttributionService(client, uamAuth);
    }

    private FranchiseAttributionClient.Attribution sent(String tenantId) {
        ArgumentCaptor<FranchiseAttributionClient.Attribution> attribution = ArgumentCaptor.forClass(FranchiseAttributionClient.Attribution.class);
        verify(client).put(eq(tenantId), attribution.capture());
        return attribution.getValue();
    }

    @Test
    void anAgentAddedCustomerIsAttributedToTheAgentAndTheirFranchise() {
        service.agentAddedCustomer("org-a", "cust-1", "fr-a", "agent-9");

        assertThat(sent("org-a")).isEqualTo(new FranchiseAttributionClient.Attribution("PASUPU_KUMKUMA_MATRIMONY_APP", "cust-1", "fr-a",
                "agent-9", null, "AGENT_CREATED"));
    }

    @Test
    void aSignUpWithAFranchiseCodeOrAReferralCodeIsAttributed() {
        service.customerSignedUp("org-a", "cust-1", "fr-a", "ref-1");
        assertThat(sent("org-a").source()).isEqualTo("FRANCHISE_CODE");

        FranchiseAttributionClient other = mock(FranchiseAttributionClient.class);
        UamAuthProperties uamAuth = mock(UamAuthProperties.class);
        when(uamAuth.primaryApplicationCode()).thenReturn("APP");
        new FranchiseAttributionService(other, uamAuth).customerSignedUp("org-b", "cust-2", " ", "ref-2");
        ArgumentCaptor<FranchiseAttributionClient.Attribution> attribution = ArgumentCaptor.forClass(FranchiseAttributionClient.Attribution.class);
        verify(other).put(eq("org-b"), attribution.capture());
        assertThat(attribution.getValue().source()).isEqualTo("REFERRAL_CODE");
        assertThat(attribution.getValue().franchiseId()).isNull();
        assertThat(attribution.getValue().referrerUserId()).isEqualTo("ref-2");
    }

    @Test
    void nothingIsSentWithoutSomebodyToAttributeOrWithoutAnOrganization() {
        service.customerSignedUp("org-a", "cust-1", null, null);
        service.agentAddedCustomer("org-a", "cust-1", "fr-a", null);
        service.agentAddedCustomer(null, "cust-1", "fr-a", "agent-9");

        verifyNoInteractions(client);
    }

    @Test
    void anOutageOrARefusalNeverFailsTheCaller() {
        when(client.put(any(), any())).thenThrow(new DownstreamUnavailableException("franchise-attribution",
                DownstreamUnavailableException.Reason.FAILED, null));
        assertThatCode(() -> service.agentAddedCustomer("org-a", "cust-1", "fr-a", "agent-9")).doesNotThrowAnyException();

        FranchiseAttributionClient refusing = mock(FranchiseAttributionClient.class);
        when(refusing.put(any(), any())).thenReturn(FranchiseAttributionClient.Outcome.REFUSED);
        UamAuthProperties uamAuth = mock(UamAuthProperties.class);
        assertThatCode(() -> new FranchiseAttributionService(refusing, uamAuth).customerSignedUp("org-a", "c", "fr-x", null))
                .doesNotThrowAnyException();
    }

    @Test
    void theNoOpWriterDoesNothing() {
        assertThatCode(() -> {
            CustomerAttributionWriter.NONE.agentAddedCustomer("org-a", "c", "f", "a");
            CustomerAttributionWriter.NONE.customerSignedUp("org-a", "c", "f", "r");
        }).doesNotThrowAnyException();
    }
}
