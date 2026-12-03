package com.railcab.wallet.domain.port;

import java.util.Collection;
import java.util.Set;

/** Which people an organization's wallet has any record of, so a name lookup never reaches another organization's people. */
public interface PersonScope {

    /** The ids among {@code userIds} that appear in the organization's wallet records (accounts, postings, disputes, cash, budgets, closes, alerts). */
    Set<String> known(String tenantId, Collection<String> userIds);
}
