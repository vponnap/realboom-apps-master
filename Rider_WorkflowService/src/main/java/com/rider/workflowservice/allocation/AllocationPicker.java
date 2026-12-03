package com.rider.workflowservice.allocation;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Chooses one person from those a step is offered to. Pure logic: no I/O, so every rule is checked directly.
 * People are always taken in user-id order, so "next in turn" means the same thing on every instance of the service.
 */
public final class AllocationPicker {

    private AllocationPicker() {
    }

    /** The first person after {@code lastAssignee} in id order, wrapping to the first; empty when nobody is offered the step. */
    public static Optional<String> roundRobin(List<String> candidates, String lastAssignee) {
        TreeSet<String> ordered = new TreeSet<>(candidates);
        if (ordered.isEmpty()) {
            return Optional.empty();
        }
        String next = lastAssignee == null ? null : ordered.higher(lastAssignee);
        return Optional.of(next != null ? next : ordered.first());
    }

    /**
     * Among the people holding the fewest open steps (a person missing from {@code openTasksByUser} holds none), the one
     * next in turn after {@code lastAssignee}. So a newcomer gets work first, and equals share it out evenly.
     */
    public static Optional<String> leastLoaded(List<String> candidates, Map<String, Long> openTasksByUser, String lastAssignee) {
        long lowest = candidates.stream().mapToLong(id -> openTasksByUser.getOrDefault(id, 0L)).min().orElse(Long.MAX_VALUE);
        List<String> leastBusy = candidates.stream().filter(id -> openTasksByUser.getOrDefault(id, 0L) == lowest).toList();
        return roundRobin(leastBusy, lastAssignee);
    }
}
