package com.railcab.franchise.domain;

import java.util.List;

/**
 * The active franchises a person owns and the ones where they are an active agent, kept apart so a token can tell an owner from an
 * agent. A person may be both (own one franchise, work in another); each list is sorted and has no duplicates.
 *
 * @param owned franchise ids the person owns
 * @param agent franchise ids where the person is an active agent
 */
public record FranchiseRoleIds(List<String> owned, List<String> agent) {

    public FranchiseRoleIds {
        owned = owned == null ? List.of() : List.copyOf(owned);
        agent = agent == null ? List.of() : List.copyOf(agent);
    }
}
