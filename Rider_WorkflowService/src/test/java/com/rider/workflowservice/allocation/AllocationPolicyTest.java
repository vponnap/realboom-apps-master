package com.rider.workflowservice.allocation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/** The allocation policy and the choosing of a person are pure logic, so every rule is checked here without the engine. */
class AllocationPolicyTest {

    // ---- strategies and rules -----------------------------------------------------------------

    @Test
    void aStrategyIsReadInAnyCaseAndWithHyphensAndBadValuesFallBack() {
        assertEquals(AllocationStrategy.ROUND_ROBIN, AllocationStrategy.parse(" round-robin ", AllocationStrategy.POOL));
        assertEquals(AllocationStrategy.LEAST_LOADED, AllocationStrategy.parse("least_loaded", AllocationStrategy.POOL));
        assertEquals(AllocationStrategy.POOL, AllocationStrategy.parse("sideways", AllocationStrategy.POOL));
        assertEquals(AllocationStrategy.POOL, AllocationStrategy.parse(null, AllocationStrategy.POOL));
        assertEquals(AllocationStrategy.POOL, AllocationStrategy.parse("  ", AllocationStrategy.POOL));
    }

    @Test
    void nothingConfiguredMeansEveryProcessStaysAPool() {
        AllocationRules rules = AllocationRules.parse(null, null);
        assertEquals(AllocationStrategy.POOL, rules.strategyFor("anything"));
    }

    @Test
    void aProcessUsesItsOwnEntryAndOthersUseTheDefault() {
        AllocationRules rules = AllocationRules.parse("LEAST_LOADED",
                "matrimony-profile-review=ROUND_ROBIN, matrimony-rm-case = pool");
        assertEquals(AllocationStrategy.ROUND_ROBIN, rules.strategyFor("matrimony-profile-review"));
        assertEquals(AllocationStrategy.POOL, rules.strategyFor("matrimony-rm-case"));
        assertEquals(AllocationStrategy.LEAST_LOADED, rules.strategyFor("generic-review"));
    }

    @Test
    void entriesMaySitOnSeparateLinesOrBeSeparatedBySemicolons() {
        AllocationRules rules = AllocationRules.parse("POOL", "a=ROUND_ROBIN\r\nb=LEAST_LOADED;c=ROUND_ROBIN");
        assertEquals(AllocationStrategy.ROUND_ROBIN, rules.strategyFor("a"));
        assertEquals(AllocationStrategy.LEAST_LOADED, rules.strategyFor("b"));
        assertEquals(AllocationStrategy.ROUND_ROBIN, rules.strategyFor("c"));
    }

    @Test
    void aTypoInOneEntryNeverSwitchesAllocationOnForTheWrongFlow() {
        AllocationRules rules = AllocationRules.parse("POOL", "good=ROUND_ROBIN, bad=ROUDN_ROBIN, =ROUND_ROBIN, nothing, other=");
        assertEquals(AllocationStrategy.ROUND_ROBIN, rules.strategyFor("good"));
        assertEquals(AllocationStrategy.POOL, rules.strategyFor("bad"));
        assertEquals(AllocationStrategy.POOL, rules.strategyFor("other"));
        assertEquals(AllocationStrategy.POOL, rules.strategyFor(null));
    }

    // ---- round robin -------------------------------------------------------------------------

    @Test
    void roundRobinTakesPeopleInIdOrderAndWrapsRound() {
        List<String> people = List.of("u3", "u1", "u2");   // order given is irrelevant
        assertEquals(Optional.of("u1"), AllocationPicker.roundRobin(people, null));
        assertEquals(Optional.of("u2"), AllocationPicker.roundRobin(people, "u1"));
        assertEquals(Optional.of("u3"), AllocationPicker.roundRobin(people, "u2"));
        assertEquals(Optional.of("u1"), AllocationPicker.roundRobin(people, "u3"));
    }

    @Test
    void roundRobinCarriesOnWhenTheLastPersonIsNoLongerOffered() {
        // u2 was last, then left the role: the next person after u2 in id order still gets the step
        assertEquals(Optional.of("u3"), AllocationPicker.roundRobin(List.of("u1", "u3"), "u2"));
        assertEquals(Optional.of("u1"), AllocationPicker.roundRobin(List.of("u1", "u3"), "u9"));
    }

    @Test
    void roundRobinWithOnePersonAlwaysPicksThem() {
        assertEquals(Optional.of("only"), AllocationPicker.roundRobin(List.of("only"), "only"));
    }

    @Test
    void nobodyOfferedMeansNobodyPicked() {
        assertTrue(AllocationPicker.roundRobin(List.of(), null).isEmpty());
        assertTrue(AllocationPicker.leastLoaded(List.of(), Map.of(), null).isEmpty());
    }

    @Test
    void duplicatesInThePoolDoNotGiveSomeoneTwoTurns() {
        assertEquals(Optional.of("u2"), AllocationPicker.roundRobin(List.of("u1", "u1", "u2"), "u1"));
    }

    // ---- least loaded ------------------------------------------------------------------------

    @Test
    void leastLoadedPicksWhoeverHoldsTheFewestOpenSteps() {
        Map<String, Long> load = Map.of("u1", 5L, "u2", 1L, "u3", 3L);
        assertEquals(Optional.of("u2"), AllocationPicker.leastLoaded(List.of("u1", "u2", "u3"), load, null));
    }

    @Test
    void aNewcomerWithNoStepsGetsWorkFirst() {
        Map<String, Long> load = Map.of("u1", 2L, "u2", 2L);   // u3 is missing, so holds none
        assertEquals(Optional.of("u3"), AllocationPicker.leastLoaded(List.of("u1", "u2", "u3"), load, "u1"));
    }

    @Test
    void tiesAreSharedOutInTurnRatherThanAlwaysGoingToTheFirstId() {
        Map<String, Long> load = Map.of("u1", 2L, "u2", 2L, "u3", 9L);
        assertEquals(Optional.of("u1"), AllocationPicker.leastLoaded(List.of("u1", "u2", "u3"), load, null));
        assertEquals(Optional.of("u2"), AllocationPicker.leastLoaded(List.of("u1", "u2", "u3"), load, "u1"));
        assertEquals(Optional.of("u1"), AllocationPicker.leastLoaded(List.of("u1", "u2", "u3"), load, "u2"));
    }
}
