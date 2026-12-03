package com.railcab.franchise.adapter.out.nms;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.UamAccess.ApplicationInfo;
import com.railcab.franchise.domain.demand.DemandAlertNotifier;
import com.railcab.franchise.domain.demand.DemandAlertStore.HotPlace;

/**
 * {@link DemandAlertNotifier} through NMS ({@code FRANCHISE_DEMAND_THRESHOLD}, email). The message goes on the bounded
 * notification executor; one that cannot be queued is logged and dropped. It carries its origin: this service, the event, the
 * organization, the place as the entity and the correlation id (there is no triggering user: the alert job sends it).
 */
@Component
class NmsDemandAlertNotifier implements DemandAlertNotifier {

    private static final Logger log = LoggerFactory.getLogger(NmsDemandAlertNotifier.class);

    private final NmsClient nms;
    private final UamAccess uam;
    private final FranchiseSettings settings;
    private final Executor executor;

    NmsDemandAlertNotifier(NmsClient nms, UamAccess uam, FranchiseSettings settings,
                           @Qualifier("franchiseNotificationExecutor") Executor executor) {
        this.nms = nms;
        this.uam = uam;
        this.settings = settings;
        this.executor = executor;
    }

    @Override
    public void thresholdReached(DemandAlert alert) {
        HotPlace place = alert.place();
        Map<String, String> variables = new HashMap<>();
        variables.put(NmsConstants.VAR_PLACE_NAME, place.name());
        variables.put(NmsConstants.VAR_PLACE_CODE, place.code());
        variables.put(NmsConstants.VAR_PLACE_TYPE, place.type());
        variables.put(NmsConstants.VAR_APPLICATION_NAME, applicationName(place.applicationCode()));
        variables.put(NmsConstants.VAR_VOTES, String.valueOf(place.votes()));
        variables.put(NmsConstants.VAR_WINDOW_DAYS, String.valueOf(alert.rule().windowDays()));
        variables.put(NmsConstants.VAR_THRESHOLD, String.valueOf(alert.rule().threshold()));
        variables.put(NmsConstants.VAR_PORTAL_URL, planningAddress());
        String event = NmsConstants.EVENT_FRANCHISE_DEMAND_THRESHOLD;
        // One id per alert, made once, so a retry of the same message is dropped by NMS.
        String messageId = NmsConstants.MESSAGE_ID_PREFIX + ":" + event + ":" + UUID.randomUUID();
        NmsNotification notification = new NmsNotification(messageId, new NmsNotification.Request(event, variables,
                alert.recipients(), null, null, null, NmsConstants.SOURCE_SERVICE, event, alert.tenantId(), null,
                NmsConstants.ENTITY_TYPE_LOCATION, place.locationId(), MDC.get(NmsConstants.CORRELATION_MDC_KEY)));
        try {
            executor.execute(() -> nms.send(notification));
        } catch (RejectedExecutionException e) {
            log.warn("Demand alert dropped, the mail queue is full: tenant={}, place={}, application={}", alert.tenantId(),
                    place.locationId(), place.applicationCode());
        }
    }

    private String applicationName(String code) {
        try {
            return uam.application(code).map(ApplicationInfo::name).filter(StringUtils::hasText).orElse(code);
        } catch (RuntimeException e) {
            log.warn("Application {} could not be described for a demand alert: {}", code, e.getMessage());
            return code;
        }
    }

    private String planningAddress() {
        String base = settings.portalUrl();
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + NmsConstants.DEMAND_PLANNING_PATH;
    }
}
