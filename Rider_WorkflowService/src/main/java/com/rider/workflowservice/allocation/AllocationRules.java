package com.rider.workflowservice.allocation;

import java.util.HashMap;
import java.util.Map;

/**
 * The allocation policy: a default strategy plus per-process overrides. The overrides are written as one setting
 * value, {@code processKey=STRATEGY} pairs separated by commas, semicolons or line breaks, for example
 * {@code matrimony-profile-review=ROUND_ROBIN, matrimony-rm-case=LEAST_LOADED}. An entry that names an unknown strategy
 * or has no process key is ignored, so a typo in a setting can never switch allocation on for the wrong flow.
 */
public final class AllocationRules {

    private static final String ENTRY_SEPARATORS = "[,;\\r\\n]+";

    private final AllocationStrategy defaultStrategy;
    private final Map<String, AllocationStrategy> byProcess;

    private AllocationRules(AllocationStrategy defaultStrategy, Map<String, AllocationStrategy> byProcess) {
        this.defaultStrategy = defaultStrategy;
        this.byProcess = byProcess;
    }

    /** Parses the settings; a blank or unknown default means {@link AllocationStrategy#POOL}. */
    public static AllocationRules parse(String defaultStrategy, String rules) {
        Map<String, AllocationStrategy> byProcess = new HashMap<>();
        if (rules != null) {
            for (String entry : rules.split(ENTRY_SEPARATORS)) {
                int equals = entry.indexOf('=');
                if (equals <= 0) {
                    continue;
                }
                String key = entry.substring(0, equals).trim();
                AllocationStrategy strategy = AllocationStrategy.parse(entry.substring(equals + 1), null);
                if (!key.isEmpty() && strategy != null) {
                    byProcess.put(key, strategy);
                }
            }
        }
        return new AllocationRules(AllocationStrategy.parse(defaultStrategy, AllocationStrategy.POOL), Map.copyOf(byProcess));
    }

    /** The strategy for a process: its own entry if it has one, otherwise the default. */
    public AllocationStrategy strategyFor(String processKey) {
        AllocationStrategy own = processKey == null ? null : byProcess.get(processKey);
        return own != null ? own : defaultStrategy;
    }
}
