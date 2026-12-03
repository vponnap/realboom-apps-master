package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.demand.DemandAlertLimits;
import com.railcab.franchise.domain.demand.DemandAlertNotifier;
import com.railcab.franchise.domain.demand.DemandAlertNotifier.DemandAlert;
import com.railcab.franchise.domain.demand.DemandAlertRule;
import com.railcab.franchise.domain.demand.DemandAlertSettings;
import com.railcab.franchise.domain.demand.DemandAlertStore;
import com.railcab.franchise.domain.demand.DemandAlertStore.HotPlace;
import com.railcab.franchise.domain.demand.DemandConstants;

/**
 * The demand alert: tells an organization when a place no franchise covers has collected enough votes for an application, using
 * that organization's own rule (threshold, window, repeat period, recipients). A place is claimed before its alert is sent, so
 * several instances never report it twice; an organization with nobody to tell is skipped without claiming, so it is reported
 * once someone is set. One organization's failure never stops the others.
 */
@Service
public class DemandAlertService {

    private static final Logger log = LoggerFactory.getLogger(DemandAlertService.class);

    private final DemandAlertStore store;
    private final DemandAlertSettings settings;
    private final DemandAlertNotifier notifier;
    private final UamAccess uam;
    private final DemandAlertLimits limits;
    private final Clock clock;

    public DemandAlertService(DemandAlertStore store, DemandAlertSettings settings, DemandAlertNotifier notifier, UamAccess uam,
                              DemandAlertLimits limits, Clock clock) {
        this.store = store;
        this.settings = settings;
        this.notifier = notifier;
        this.uam = uam;
        this.limits = limits;
        this.clock = clock;
    }

    /** One run over every organization with recent votes; returns how many alerts were sent. */
    public int run() {
        Instant now = clock.instant();
        List<String> tenants = store.tenantsWithVotesSince(now.minus(Duration.ofDays(DemandConstants.ALERT_MAX_DAYS)),
                limits.maxOrganizations());
        int sent = 0;
        for (String tenant : tenants) {
            try {
                sent += runFor(tenant, now);
            } catch (RuntimeException e) {
                log.warn("franchise.demand-alert.organization-failed tenant={} reason={}", tenant, e.getMessage());
            }
        }
        return sent;
    }

    private int runFor(String tenant, Instant now) {
        DemandAlertRule rule = settings.rule(tenant);
        if (!rule.enabled()) {
            return 0;
        }
        Instant repeatSince = now.minus(Duration.ofDays(rule.repeatDays()));
        List<HotPlace> places = store.hotPlaces(tenant, now.minus(Duration.ofDays(rule.windowDays())), rule.threshold(), repeatSince,
                limits.maxPlaces());
        if (places.isEmpty()) {
            return 0;
        }
        List<String> recipients = recipients(tenant, rule);
        if (recipients.isEmpty()) {
            log.warn("franchise.demand-alert.no-recipient tenant={} places={}", tenant, places.size());
            return 0;
        }
        int sent = 0;
        for (HotPlace place : places) {
            if (store.claim(tenant, place, now, repeatSince)) {
                notifier.thresholdReached(new DemandAlert(tenant, place, rule, recipients));
                sent++;
            }
        }
        return sent;
    }

    private List<String> recipients(String tenant, DemandAlertRule rule) {
        if (!rule.recipients().isEmpty()) {
            return rule.recipients();
        }
        Optional<String> support = uam.supportEmail(tenant);
        return support.filter(email -> !email.isBlank()).map(email -> List.of(email.trim())).orElse(List.of());
    }
}
