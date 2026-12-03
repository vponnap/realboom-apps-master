package com.railcab.wallet.application.view;

import java.util.List;

/**
 * Everything the ledger holds for one user (customer and/or agent accounts).
 *
 * @param userId          user
 * @param accounts        the user's accounts
 * @param perAppByAccount per-app totals of each account
 * @param agentLink       the user's ACTIVE link to an agent (as a customer), or null
 */
public record AdminUserWallet(String userId, List<AccountView> accounts, List<AccountPerApp> perAppByAccount,
                              AgentLinkView agentLink) {
}
