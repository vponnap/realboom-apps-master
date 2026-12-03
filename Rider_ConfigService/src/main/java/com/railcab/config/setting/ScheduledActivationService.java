package com.railcab.config.setting;

import java.time.Clock;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.config.lock.SchedulerLock;
import com.railcab.config.setting.persistence.ConfigValue;
import com.railcab.config.setting.repository.ConfigValueRepository;

/**
 * Activates scheduled changes whose time has come. Runs under a {@link SchedulerLock} so only one instance does
 * it at a time; each row is activated in its own transaction by {@link SettingChangeService#activatePending}, which
 * is itself safe against a second runner.
 */
@Service
public class ScheduledActivationService {
    private static final Logger log = LoggerFactory.getLogger(ScheduledActivationService.class);

    private final ConfigValueRepository values;
    private final SettingChangeService changes;
    private final SchedulerLock lock;
    private final Clock clock;

    public ScheduledActivationService(ConfigValueRepository values, SettingChangeService changes, SchedulerLock lock,
                                      Clock clock) {
        this.values = values;
        this.changes = changes;
        this.lock = lock;
        this.clock = clock;
    }

    /**
     * Activates every due change.
     *
     * @return how many changes were activated (0 also when another instance holds the lock)
     */
    public int activateDue() {
        if (!lock.tryAcquire(SettingConstants.LOCK_ACTIVATION, SettingConstants.ACTIVATION_LOCK_TTL_MS)) {
            return 0;
        }
        try {
            int activated = 0;
            List<ConfigValue> due = values.findDuePending(clock.instant(), SettingConstants.ACTIVATION_BATCH);
            for (ConfigValue row : due) {
                try {
                    if (changes.activatePending(row.getSettingKey(), row.getScopeType(), row.getScopeId(), row.getTenantId())) {
                        activated++;
                    }
                } catch (RuntimeException e) {
                    log.warn("config.activation.failed key={} scope={} reason={}", row.getSettingKey(), row.getScopeType(),
                            e.getClass().getSimpleName());
                }
            }
            return activated;
        } finally {
            lock.release(SettingConstants.LOCK_ACTIVATION);
        }
    }
}
