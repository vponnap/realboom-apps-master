package com.matrimonial.api.service.notification;

import com.matrimonial.api.domain.DomainEnums.NotificationChannel;
import com.matrimonial.api.domain.DomainEnums.NotificationType;
import com.matrimonial.api.domain.NotificationPreference;

/** Which delivery channel a member chose for a kind of event; with no choice made, push. */
final class NotificationRouting {

    private NotificationRouting() {
    }

    static NotificationChannel channelFor(NotificationPreference preference, NotificationType type) {
        if (preference == null || type == null) {
            return NotificationChannel.PUSH;
        }
        NotificationChannel chosen = switch (type) {
            case NEW_INTEREST -> preference.getNewInterestChannel();
            case INTEREST_ACCEPTED -> preference.getInterestAcceptedChannel();
            case NEW_MATCH -> preference.getNewMatchChannel();
            case NEW_MESSAGE -> preference.getNewMessageChannel();
            case AGENT_REQUEST, INTRODUCTION_UPDATE -> NotificationChannel.PUSH;
        };
        return chosen == null ? NotificationChannel.PUSH : chosen;
    }
}
