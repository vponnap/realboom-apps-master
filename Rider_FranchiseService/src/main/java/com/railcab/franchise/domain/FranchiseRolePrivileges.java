package com.railcab.franchise.domain;

import java.util.Set;

/**
 * The privileges (exact names in privilege.json) the two fixed franchise roles of every application carry. They are sent to UAM
 * every time a role is ensured, and UAM adds whichever of them a role lacks (never removing one), so a role made empty by an
 * older release is repaired. They hold only the person's own screens: nothing that sets a money rule, approves a payout or
 * views every franchise's ledger; platform staff get those through a separate role granted in Access management.
 */
public final class FranchiseRolePrivileges {

    public static final String FRANCHISE_MINE_LIST = "FRANCHISE_MINE_LIST";
    public static final String FRANCHISE_AGENT_LIST = "FRANCHISE_AGENT_LIST";
    public static final String FRANCHISE_AGENT_CREATE = "FRANCHISE_AGENT_CREATE";
    public static final String FRANCHISE_AGENT_REQUEST_CREATE = "FRANCHISE_AGENT_REQUEST_CREATE";
    public static final String FRANCHISE_MEMBER_LIST = "FRANCHISE_MEMBER_LIST";
    public static final String LEDGER_ENTRY_MINE_LIST = "LEDGER_ENTRY_MINE_LIST";
    public static final String COMMISSION_STATEMENT_MINE_READ = "COMMISSION_STATEMENT_MINE_READ";
    public static final String PAYOUT_REQUEST_CREATE = "PAYOUT_REQUEST_CREATE";
    public static final String PAYOUT_REQUEST_MINE_LIST = "PAYOUT_REQUEST_MINE_LIST";
    public static final String FRANCHISE_AGENT_DEAL_UPDATE = "FRANCHISE_AGENT_DEAL_UPDATE";
    public static final String FRANCHISE_AGENT_DEAL_READ = "FRANCHISE_AGENT_DEAL_READ";
    public static final String FRANCHISE_AGENT_DEAL_MINE_READ = "FRANCHISE_AGENT_DEAL_MINE_READ";
    public static final String WALLET_SELF_STATEMENT_READ ="WALLET_SELF_STATEMENT_READ";
    public static final String WALLET_SELF_STATEMENT_MONTH_LIST = "WALLET_SELF_STATEMENT_MONTH_LIST";
    public static final String WALLET_SELF_STATEMENT_SUMMARY_READ = "WALLET_SELF_STATEMENT_SUMMARY_READ";
    public static final String WALLET_SELF_STATEMENT_EXPORT_READ = "WALLET_SELF_STATEMENT_EXPORT_READ";
    public static final String NMS_IN_APP_NOTIFICATION_LIST = "NMS_IN_APP_NOTIFICATION_LIST";
    public static final String NMS_IN_APP_NOTIFICATION_UNREAD_COUNT = "NMS_IN_APP_NOTIFICATION_UNREAD_COUNT";
    public static final String NMS_IN_APP_NOTIFICATION_MARK_READ = "NMS_IN_APP_NOTIFICATION_MARK_READ";
    public static final String NMS_IN_APP_NOTIFICATION_MARK_ALL_READ = "NMS_IN_APP_NOTIFICATION_MARK_ALL_READ";
    public static final String NMS_IN_APP_WS_CONNECT = "NMS_IN_APP_WS_CONNECT";

    /** The person's own wallet statement (the wallet service answers for the signed-in person alone): owners and agents both open it. */
    private static final Set<String> OWN_WALLET_STATEMENT = Set.of(WALLET_SELF_STATEMENT_READ, WALLET_SELF_STATEMENT_MONTH_LIST,
            WALLET_SELF_STATEMENT_SUMMARY_READ, WALLET_SELF_STATEMENT_EXPORT_READ);

    /** The person's own in-app notifications and the live connection that delivers them (each call answers for the signed-in person alone). */
    private static final Set<String> OWN_NOTIFICATIONS = Set.of(NMS_IN_APP_NOTIFICATION_LIST, NMS_IN_APP_NOTIFICATION_UNREAD_COUNT, NMS_IN_APP_NOTIFICATION_MARK_READ, NMS_IN_APP_NOTIFICATION_MARK_ALL_READ, NMS_IN_APP_WS_CONNECT);

    /** Owner: their franchises, agents and members, their own earnings, their own payouts and their own wallet statement. */
    public static final Set<String> OWNER = union(Set.of(FRANCHISE_MINE_LIST, FRANCHISE_AGENT_LIST, FRANCHISE_AGENT_CREATE,
            FRANCHISE_AGENT_REQUEST_CREATE, FRANCHISE_MEMBER_LIST, LEDGER_ENTRY_MINE_LIST, COMMISSION_STATEMENT_MINE_READ,
            PAYOUT_REQUEST_CREATE, PAYOUT_REQUEST_MINE_LIST, FRANCHISE_AGENT_DEAL_UPDATE, FRANCHISE_AGENT_DEAL_READ, FRANCHISE_AGENT_DEAL_MINE_READ), union(OWN_WALLET_STATEMENT, OWN_NOTIFICATIONS));

    /**
     * Agent: only their own earnings, their own payouts and their own deal (the "mine" calls answer for the signed-in person alone).
     * {@code FRANCHISE_MINE_LIST} lists the franchises they work in, which the payout screen needs to pick one.
     */
    public static final Set<String> AGENT = union(Set.of(FRANCHISE_MINE_LIST, LEDGER_ENTRY_MINE_LIST, COMMISSION_STATEMENT_MINE_READ,
            PAYOUT_REQUEST_CREATE, PAYOUT_REQUEST_MINE_LIST, FRANCHISE_AGENT_DEAL_MINE_READ), union(OWN_WALLET_STATEMENT, OWN_NOTIFICATIONS));

    private FranchiseRolePrivileges() {
    }

    private static Set<String> union(Set<String> first, Set<String> second) {
        Set<String> all = new java.util.HashSet<>(first);
        all.addAll(second);
        return Set.copyOf(all);
    }
}
