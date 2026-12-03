package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.model.DirectoryUser;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** A person of another organization cannot be found, granted credits or loaded by this organization's staff. */
class OrganizationScopeIntegrationTest extends AbstractWalletIntegrationTest {

    private void outsideOrganization(String... outsiders) {
        Set<String> out = Set.of(outsiders);
        when(directory.notInOrganization(anyString(), any(Collection.class)))
                .thenAnswer(inv -> ((Collection<String>) inv.getArgument(1)).stream().filter(out::contains).collect(Collectors.toSet()));
    }

    @Test
    void creditsCannotBeGrantedToAPersonOfAnotherOrganization() {
        String foreigner = newUser("other-org");
        outsideOrganization(foreigner);
        error(call("POST", BASE + "/admin/grants", bearer(adminToken(), key()),
                Map.of("userId", foreigner, "amount", "10", "appCode", "MATRIMONY", "reason", "x")), 404, "CUSTOMER_NOT_FOUND");
    }

    @Test
    void anAgentCannotLoadCreditsToAPersonOfAnotherOrganization() {
        String agent = newUser("agent");
        topUp(agent, "500");
        String foreigner = newUser("other-org");
        outsideOrganization(foreigner);
        error(call("POST", BASE + "/agent/loads", bearer(agentToken(agent), key()),
                Map.of("customerUserId", foreigner, "amount", "10", "appCode", "MATRIMONY")), 404, "CUSTOMER_NOT_FOUND");
    }

    @Test
    void theCustomerLookupLeavesOutPeopleOfOtherOrganizations() {
        String agent = newUser("agent");
        String mine = newUser("mine");
        String foreigner = newUser("other-org");
        when(directory.lookup(anyString(), anyInt())).thenReturn(List.of(
                new DirectoryUser(mine, "Mine", "******1111", "m***@x.com", List.of()),
                new DirectoryUser(foreigner, "Foreigner", "******2222", "f***@x.com", List.of())));
        outsideOrganization(foreigner);

        JsonNode found = ok(call("GET", BASE + "/agent/customers/lookup?q=1111111", bearer(agentToken(agent)), null));
        assertThat(found.findValuesAsText("userId")).containsExactly(mine);
    }
}
