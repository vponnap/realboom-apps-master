package com.railcab.uam.userpreference;

import java.time.LocalDateTime;

import com.railcab.uam.helper.AccessibilityPreference;
import com.railcab.uam.helper.DashboardPreference;
import com.railcab.uam.helper.NotificationPreference;
import com.railcab.uam.helper.RegionalPreference;
import com.railcab.uam.helper.UiPreference;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Pure domain model -- see {@code persistence.mongo.UserPreferenceDocument} /
 * {@code persistence.jpa.UserPreferenceEntity}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPreference {

    private String id;

    private String tenantId;

    private String userId;

    /**
     * Null = Global preference.
     */
    private String applicationId;

    private UiPreference ui;

    private NotificationPreference notification;

    private DashboardPreference dashboard;

    private AccessibilityPreference accessibility;

    private RegionalPreference regional;

    @Builder.Default
    private Boolean active = true;

    private Long version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
