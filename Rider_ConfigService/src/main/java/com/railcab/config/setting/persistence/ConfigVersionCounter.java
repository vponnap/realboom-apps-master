package com.railcab.config.setting.persistence;

import com.railcab.config.setting.SettingConstants;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** The single-row global change counter (table {@code config_version_counter}, id is always 1). */
@Entity
@Table(name = "config_version_counter")
@Getter
@Setter
public class ConfigVersionCounter {

    @Id
    @Column(name = "id")
    private Integer id = SettingConstants.VERSION_COUNTER_ID;

    @Column(name = "current_version", nullable = false)
    private long currentVersion;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
