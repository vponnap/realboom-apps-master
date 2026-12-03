package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.model.TeamMember;
import com.railcab.wallet.domain.model.TeamNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * An admin funds a manager, the manager shares with the team (equal and different amounts), a team member spends, and the
 * movement view shows it all, over HTTP on a real PostgreSQL.
 */
class TeamDistributionIntegrationTest extends AbstractWalletIntegrationTest {

    private JsonNode share(String manager, Map<String, Object> body) {
        return ok(call("POST", BASE + "/me/team/distributions", bearer(customerToken(manager), key()), body));
    }

    private static Map<String, Object> item(String user, String amount) {
        return Map.of("recipientUserId", user, "amount", amount);
    }

    private static JsonNode node(JsonNode movement, String userId) {
        for (JsonNode n : movement.get("nodes")) {
            if (n.get("userId").asText().equals(userId)) {
                return n;
            }
        }
        throw new AssertionError("no node for " + userId + " in " + movement);
    }

    @Test
    void adminFundsAManagerWhoSharesWithTheTeamAndTheMovementIsVisible() {
        String manager = newUser("mgr");
        String asha = newUser("asha");
        String bala = newUser("bala");
        String chitra = newUser("chitra");
        when(directory.directReports(any(), eq(manager)))
                .thenReturn(List.of(new TeamMember(asha, "Asha"), new TeamMember(bala, "Bala")));
        when(directory.teamTree(any(), eq(manager))).thenReturn(List.of(
                new TeamNode(asha, "Asha", manager), new TeamNode(bala, "Bala", manager), new TeamNode(chitra, "Chitra", asha)));
        when(directory.directReports(any(), eq(asha))).thenReturn(List.of(new TeamMember(chitra, "Chitra")));

        grant(manager, "MATRIMONY", "1000");

        // equal shares: 300 each
        JsonNode first = share(manager, Map.of("appCode", "MATRIMONY", "note", "october",
                "items", List.of(item(asha, "300.00"), item(bala, "300.00"))));
        assertThat(first.get("journalType").asText()).isEqualTo("MEMBER_TRANSFER");
        assertThat(first.get("totalAmount").path("value").asText()).isEqualTo("600.00");
        assertThat(wallet(manager).get("balance").path("value").asText()).isEqualTo("400.00");
        assertThat(wallet(asha).get("balance").path("value").asText()).isEqualTo("300.00");

        // a different amount, and Asha passes some on to her own team
        share(manager, Map.of("appCode", "MATRIMONY", "items", List.of(item(bala, "50.00"))));
        share(asha, Map.of("appCode", "MATRIMONY", "items", List.of(item(chitra, "120.00"))));
        // Bala uses some of what he received
        ok(consume(bala, "100", key()));

        // someone who is not on the team is refused, and nothing moves
        error(call("POST", BASE + "/me/team/distributions", bearer(customerToken(manager), key()),
                Map.of("appCode", "MATRIMONY", "items", List.of(item(chitra, "10.00")))), 403, "FORBIDDEN");
        assertThat(wallet(manager).get("balance").path("value").asText()).isEqualTo("350.00");

        // the manager's own view
        JsonNode movement = ok(call("GET", BASE + "/me/team/movement", bearer(customerToken(manager)), null));
        assertThat(movement.get("rootUserId").asText()).isEqualTo(manager);
        assertThat(movement.get("nodes").get(0).get("userId").asText()).isEqualTo(manager);
        JsonNode top = node(movement, manager);
        assertThat(top.get("funded").path("value").asText()).isEqualTo("1000.00");
        assertThat(top.get("shared").path("value").asText()).isEqualTo("650.00");
        assertThat(top.get("balance").path("value").asText()).isEqualTo("350.00");
        assertThat(node(movement, asha).get("received").path("value").asText()).isEqualTo("300.00");
        assertThat(node(movement, asha).get("shared").path("value").asText()).isEqualTo("120.00");
        assertThat(node(movement, bala).get("received").path("value").asText()).isEqualTo("350.00");
        assertThat(node(movement, bala).get("spent").path("value").asText()).isEqualTo("100.00");
        assertThat(node(movement, chitra).get("depth").asInt()).isEqualTo(2);
        assertThat(node(movement, chitra).get("received").path("value").asText()).isEqualTo("120.00");
        // a branch total: the manager's whole tree holds 350 + 180 + 250 + 120 = 900 and used 100
        assertThat(top.get("subtreeBalance").path("value").asText()).isEqualTo("900.00");
        assertThat(top.get("subtreeSpent").path("value").asText()).isEqualTo("100.00");
        assertThat(node(movement, asha).get("subtreeBalance").path("value").asText()).isEqualTo("300.00");

        // an admin can open the same view for the manager
        JsonNode asAdmin = ok(call("GET", BASE + "/admin/users/" + manager + "/team-movement", bearer(adminToken()), null));
        assertThat(node(asAdmin, manager).get("shared").path("value").asText()).isEqualTo("650.00");

        // the shared journal is traceable: one journal, a debit for the manager, a credit per person
        JsonNode detail = journal(first.get("journalId").asText());
        assertThat(detail.get("entries")).hasSize(3);
    }

    @Test
    void aSharedAmountMoreThanTheWalletIsRefusedAndNothingMoves() {
        String manager = newUser("mgr");
        String asha = newUser("asha");
        when(directory.directReports(any(), eq(manager))).thenReturn(List.of(new TeamMember(asha, "Asha")));
        grant(manager, "MATRIMONY", "100");

        error(call("POST", BASE + "/me/team/distributions", bearer(customerToken(manager), key()),
                Map.of("appCode", "MATRIMONY", "items", List.of(item(asha, "100.01")))), 409, "INSUFFICIENT_BALANCE");

        assertThat(wallet(manager).get("balance").path("value").asText()).isEqualTo("100.00");
        assertThat(wallet(asha).get("balance").path("value").asText()).isEqualTo("0.00");
    }
}
