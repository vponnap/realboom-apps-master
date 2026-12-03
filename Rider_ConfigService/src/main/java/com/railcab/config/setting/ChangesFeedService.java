package com.railcab.config.setting;

import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.config.setting.persistence.ConfigValueHistory;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.config.setting.repository.ConfigVersionCounterRepository;

/**
 * Polling fallback for services that missed a change event: which keys changed after a given version. Built from
 * the history table, so it lists exactly the changes that took effect (scheduled ones appear when activated).
 */
@Service
public class ChangesFeedService {

    /** One changed key in one scope. */
    public record ChangedKey(long version, String key, String scopeType, String scopeId) {
    }

    /**
     * @param currentVersion the global counter now
     * @param changes        changes with version greater than {@code since}, oldest first (at most one page)
     * @param truncated      true when more changes exist beyond this page; call again with the last version seen
     */
    public record Feed(long currentVersion, List<ChangedKey> changes, boolean truncated) {
    }

    private final ConfigValueHistoryRepository history;
    private final ConfigVersionCounterRepository counter;

    public ChangesFeedService(ConfigValueHistoryRepository history, ConfigVersionCounterRepository counter) {
        this.history = history;
        this.counter = counter;
    }

    /** Changes after {@code since} (a negative value counts as 0). */
    public Feed since(long since) {
        long current = counter.current();
        List<ConfigValueHistory> rows = history.findChangedAfter(Math.max(since, 0), SettingConstants.MAX_CHANGES_PER_FEED + 1);
        boolean truncated = rows.size() > SettingConstants.MAX_CHANGES_PER_FEED;
        List<ChangedKey> changes = rows.stream().limit(SettingConstants.MAX_CHANGES_PER_FEED)
                .map(h -> new ChangedKey(h.getVersion(), h.getSettingKey(), h.getScopeType().name(), h.getScopeId())).toList();
        return new Feed(current, changes, truncated);
    }
}
