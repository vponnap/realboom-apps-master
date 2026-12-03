package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.port.WalletReadPort.UserFlow;
import com.railcab.wallet.application.view.TeamMovementNode;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.application.view.TeamMovementView;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.TeamNode;
import com.railcab.wallet.domain.port.UserDirectory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shows where a manager's credits went down the organization structure: for each person what is in their wallet, what
 * came in from outside the team, what their manager shared with them, what they shared on and what they used, with
 * totals for everyone below. The structure comes from Rider_UAM; the numbers come from the ledger. Read-only.
 */
@Service
public class TeamMovementService {

    private final UserDirectory directory;
    private final WalletReadPort read;

    public TeamMovementService(UserDirectory directory, WalletReadPort read) {
        this.directory = directory;
        this.read = read;
    }

    /**
     * @param tenantId   the organization (from the caller's token)
     * @param rootUserId the manager at the top of the view
     * @param appCode    only movements in this app, or null for all
     * @param from       window start, or null
     * @param to         window end (exclusive), or null
     */
    public TeamMovementView movement(String tenantId, String rootUserId, String appCode, Instant from, Instant to) {
        String root = Inputs.required(rootUserId, "userId");
        List<TeamNode> team = directory.teamTree(tenantId, root);
        if (team.size() + 1 > WalletApplicationConstants.TEAM_MAX_PEOPLE) {
            throw Inputs.invalid("This team is too large to show at once");
        }
        Map<String, TeamNode> byUser = new LinkedHashMap<>();
        team.forEach(node -> byUser.put(node.userId(), node));
        Set<String> everyone = new LinkedHashSet<>();
        everyone.add(root);
        everyone.addAll(byUser.keySet());

        Map<String, BigDecimal> balances = read.walletBalances(tenantId, everyone);
        Map<String, Map<String, BigDecimal>> flows = flowsByUser(read.userFlows(tenantId, everyone, appCode, from, to));

        Map<String, List<String>> children = new HashMap<>();
        for (TeamNode node : team) {
            // someone whose manager has no account (or is not in the tree) hangs under the top
            String parent = node.managerUserId() != null && everyone.contains(node.managerUserId()) ? node.managerUserId() : root;
            children.computeIfAbsent(parent, k -> new ArrayList<>()).add(node.userId());
        }
        List<TeamMovementNode> nodes = new ArrayList<>();
        walk(root, null, 0, byUser, children, balances, flows, nodes, new LinkedHashSet<>());
        return new TeamMovementView(root, nodes);
    }

    /** Adds the person and everyone below them in tree order; returns {subtree balance, subtree spent}. */
    private BigDecimal[] walk(String userId, String managerUserId, int depth, Map<String, TeamNode> byUser,
                              Map<String, List<String>> children, Map<String, BigDecimal> balances,
                              Map<String, Map<String, BigDecimal>> flows, List<TeamMovementNode> out, Set<String> visited) {
        if (!visited.add(userId)) {
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
        }
        Map<String, BigDecimal> flow = flows.getOrDefault(userId, Map.of());
        BigDecimal balance = balances.getOrDefault(userId, BigDecimal.ZERO);
        BigDecimal funded = flow(flow, Direction.CREDIT, JournalType.ADMIN_GRANT)
                .add(flow(flow, Direction.CREDIT, JournalType.AGENT_LOAD)).add(flow(flow, Direction.CREDIT, JournalType.PURCHASE));
        BigDecimal received = flow(flow, Direction.CREDIT, JournalType.MEMBER_TRANSFER);
        BigDecimal shared = flow(flow, Direction.DEBIT, JournalType.MEMBER_TRANSFER);
        BigDecimal spent = flow(flow, Direction.DEBIT, JournalType.CONSUME).subtract(flow(flow, Direction.CREDIT, JournalType.REFUND))
                .max(BigDecimal.ZERO);
        int index = out.size();
        out.add(null);
        BigDecimal subtreeBalance = balance;
        BigDecimal subtreeSpent = spent;
        for (String child : children.getOrDefault(userId, List.of())) {
            BigDecimal[] below = walk(child, userId, depth + 1, byUser, children, balances, flows, out, visited);
            subtreeBalance = subtreeBalance.add(below[0]);
            subtreeSpent = subtreeSpent.add(below[1]);
        }
        TeamNode known = byUser.get(userId);
        out.set(index, new TeamMovementNode(userId, known == null ? null : known.displayName(), managerUserId, depth,
                ViewFormat.amount(balance), ViewFormat.amount(funded), ViewFormat.amount(received), ViewFormat.amount(shared),
                ViewFormat.amount(spent), ViewFormat.amount(subtreeBalance), ViewFormat.amount(subtreeSpent)));
        return new BigDecimal[]{subtreeBalance, subtreeSpent};
    }

    private static Map<String, Map<String, BigDecimal>> flowsByUser(List<UserFlow> flows) {
        Map<String, Map<String, BigDecimal>> byUser = new HashMap<>();
        for (UserFlow f : flows) {
            byUser.computeIfAbsent(f.userId(), k -> new HashMap<>()).merge(key(f.direction(), f.journalType()), f.amount(), BigDecimal::add);
        }
        return byUser;
    }

    private static BigDecimal flow(Map<String, BigDecimal> flow, Direction direction, JournalType type) {
        return flow.getOrDefault(key(direction, type), BigDecimal.ZERO);
    }

    private static String key(Direction direction, JournalType type) {
        return direction + ":" + type;
    }
}
