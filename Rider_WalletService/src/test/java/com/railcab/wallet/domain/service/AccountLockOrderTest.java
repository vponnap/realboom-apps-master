package com.railcab.wallet.domain.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** One fixed order for every lock set: party accounts by id, then system accounts by id. */
class AccountLockOrderTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final UUID D = UUID.fromString("00000000-0000-0000-0000-00000000000d");

    @Test
    void partyAccountsComeFirstThenSystemAccountsEachInIdOrder() {
        // A and C are system accounts with the lowest ids: plain id order would lock them first
        assertThat(AccountLockOrder.order(List.of(D, C, B, A), Set.of(A, C))).containsExactly(B, D, A, C);
    }

    @Test
    void theOrderDoesNotDependOnTheOrderTheIdsArriveIn() {
        List<UUID> ids = new ArrayList<>(List.of(A, B, C, D));
        List<UUID> expected = AccountLockOrder.order(ids, Set.of(B));
        for (int i = 0; i < 10; i++) {
            Collections.shuffle(ids);
            assertThat(AccountLockOrder.order(ids, Set.of(B))).isEqualTo(expected);
        }
        assertThat(expected).containsExactly(A, C, D, B);
    }

    @Test
    void duplicatesAreLockedOnce() {
        assertThat(AccountLockOrder.order(List.of(B, A, B, A), Set.of())).containsExactly(A, B);
    }

    @Test
    void anyTwoLockSetsAgreeOnTheRelativeOrderOfTheAccountsTheyShare() {
        Set<UUID> system = Set.of(A);
        List<UUID> first = AccountLockOrder.order(List.of(A, B, C), system);
        List<UUID> second = AccountLockOrder.order(List.of(C, A, D), system);
        // shared accounts A and C appear in the same relative order in both, so two postings can never wait in a cycle
        assertThat(first.indexOf(C)).isLessThan(first.indexOf(A));
        assertThat(second.indexOf(C)).isLessThan(second.indexOf(A));
    }
}
