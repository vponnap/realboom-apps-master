package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.port.WalletReadPort.UserFlow;
import com.railcab.wallet.application.view.TeamMovementNode;
import com.railcab.wallet.application.view.TeamMovementView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.TeamNode;
import com.railcab.wallet.domain.port.UserDirectory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The team money movement view: tree order, per-person figures and branch totals, from a directory and the ledger. */
class TeamMovementServiceTest {

    private final UserDirectory directory = mock(UserDirectory.class);
    private final WalletReadPort read = mock(WalletReadPort.class);
    private final TeamMovementService service = new TeamMovementService(directory, read);

    private static UserFlow flow(String user, JournalType type, Direction direction, String amount) {
        return new UserFlow(user, type, direction, new BigDecimal(amount));
    }

    @Test
    void showsTheManagerFirstThenTheTeamInTreeOrderWithBranchTotals() {
        when(directory.teamTree("t1", "boss")).thenReturn(List.of(
                new TeamNode("bala", "Bala", "asha"), new TeamNode("asha", "Asha", "boss")));
        when(read.walletBalances(anyString(), any())).thenReturn(Map.of("boss", new BigDecimal("400"),
                "asha", new BigDecimal("200"), "bala", new BigDecimal("50")));
        when(read.userFlows(anyString(), any(), any(), any(), any())).thenReturn(List.of(
                flow("boss", JournalType.ADMIN_GRANT, Direction.CREDIT, "1000"),
                flow("boss", JournalType.MEMBER_TRANSFER, Direction.DEBIT, "600"),
                flow("asha", JournalType.MEMBER_TRANSFER, Direction.CREDIT, "300"),
                flow("asha", JournalType.MEMBER_TRANSFER, Direction.DEBIT, "100"),
                flow("bala", JournalType.MEMBER_TRANSFER, Direction.CREDIT, "100"),
                flow("bala", JournalType.CONSUME, Direction.DEBIT, "70"),
                flow("bala", JournalType.REFUND, Direction.CREDIT, "20")));

        TeamMovementView view = service.movement("t1", "boss", null, null, null);

        assertThat(view.nodes()).extracting(TeamMovementNode::userId).containsExactly("boss", "asha", "bala");
        assertThat(view.nodes()).extracting(TeamMovementNode::depth).containsExactly(0, 1, 2);
        TeamMovementNode boss = view.nodes().get(0);
        assertThat(boss.funded().value()).isEqualByComparingTo("1000.00");
        assertThat(boss.shared().value()).isEqualByComparingTo("600.00");
        assertThat(boss.subtreeBalance().value()).isEqualByComparingTo("650.00");
        TeamMovementNode bala = view.nodes().get(2);
        assertThat(bala.managerUserId()).isEqualTo("asha");
        assertThat(bala.spent().value()).as("consumption less refunds").isEqualByComparingTo("50.00");
        assertThat(boss.subtreeSpent().value()).isEqualByComparingTo("50.00");
    }

    @Test
    void someoneWhoseManagerIsNotInTheTreeHangsUnderTheTop() {
        when(directory.teamTree("t1", "boss")).thenReturn(List.of(new TeamNode("orphan", "Orphan", null)));
        when(read.walletBalances(anyString(), any())).thenReturn(Map.of());
        when(read.userFlows(anyString(), any(), any(), any(), any())).thenReturn(List.of());

        TeamMovementView view = service.movement("t1", "boss", null, null, null);

        assertThat(view.nodes()).extracting(TeamMovementNode::userId).containsExactly("boss", "orphan");
        assertThat(view.nodes().get(1).managerUserId()).isEqualTo("boss");
        assertThat(view.nodes().get(1).balance().value()).isEqualByComparingTo("0.00");
    }

    @Test
    void aManagerWithNoTeamStillGetsTheirOwnRow() {
        when(directory.teamTree("t1", "solo")).thenReturn(List.of());
        when(read.walletBalances(anyString(), any())).thenReturn(Map.of("solo", new BigDecimal("5")));
        when(read.userFlows(anyString(), any(), any(), any(), any())).thenReturn(List.of());

        assertThat(service.movement("t1", "solo", null, null, null).nodes()).hasSize(1);
    }

    @Test
    void aTeamTooLargeToShowIsRefusedNotCutOff() {
        List<TeamNode> huge = IntStream.range(0, WalletApplicationConstants.TEAM_MAX_PEOPLE)
                .mapToObj(i -> new TeamNode("u" + i, "U" + i, "boss")).toList();
        when(directory.teamTree("t1", "boss")).thenReturn(huge);

        assertThatThrownBy(() -> service.movement("t1", "boss", null, null, null)).isInstanceOf(WalletDomainException.class);
    }
}
