package com.rider.dispatchservice.driver.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.dispatchservice.client.FranchiseServiceClient;
import com.rider.dispatchservice.client.dto.FranchiseSubscriptionStatus;
import com.rider.dispatchservice.driver.SubscriptionGateConstants;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverSubscriptionGateEntity;
import com.rider.dispatchservice.driver.repository.DriverSubscriptionGateRepository;
import com.rider.dispatchservice.shared.exception.GoOnlineRefusedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * The go-online subscription check (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D11). Before a driver goes online Dispatch asks
 * Rider_FranchiseService whether their organization requires a subscription and whether theirs is active; a driver who needs one and
 * has none is refused with a code the Driver app reads. The answer is kept per driver ({@code driver_subscription_gate}) and reused
 * for {@code dispatch.subscription-gate.cache-ttl}. When Franchise cannot be reached the driver may go online only when their last
 * known answer let them work (no subscription needed, or an active one); otherwise they are asked to try again. A driver stored
 * without an organization (legacy data) cannot be checked and is not stopped.
 */
@Service
@Slf4j
public class DriverSubscriptionGate {

    private final FranchiseServiceClient franchise;
    private final DriverSubscriptionGateRepository answers;
    private final Clock clock;
    private final Duration cacheTtl;

    public DriverSubscriptionGate(FranchiseServiceClient franchise, DriverSubscriptionGateRepository answers, Clock clock,
                                  @Value("${dispatch.subscription-gate.cache-ttl:PT1M}") Duration cacheTtl) {
        this.franchise = franchise;
        this.answers = answers;
        this.clock = clock;
        this.cacheTtl = cacheTtl;
    }

    /**
     * @throws GoOnlineRefusedException when the driver may not go online: 409 SUBSCRIPTION_REQUIRED or SUBSCRIPTION_BLOCKED_DUES,
     *                                  503 SUBSCRIPTION_CHECK_UNAVAILABLE (only
     *                                  when the last known answer refused work)
     */
    public void checkGoOnline(DriverEntity driver) {
        String tenantId = driver.getTenantId();
        if (!StringUtils.hasText(tenantId)) {
            log.warn("Driver {} has no organization; the subscription check is skipped", driver.getId());
            return;
        }
        Instant now = clock.instant();
        Optional<DriverSubscriptionGateEntity> last = answers.find(driver.getId(), tenantId);
        if (last.isPresent() && last.get().getCheckedAt().plus(cacheTtl).isAfter(now)) {
            decide(last.get());
            return;
        }
        FranchiseSubscriptionStatus status;
        try {
            status = franchise.subscriptionStatus(driver.getId(), tenantId);
        } catch (DownstreamUnavailableException e) {
            if (last.isPresent() && last.get().allowsWork()) {
                log.warn("Franchise unreachable; driver {} goes online on their last known subscription answer", driver.getId());
                return;
            }
            if (last.isEmpty()) {
                // Never checked before (e.g. right after the release): an outage of the franchise service must not keep every
                // driver offline. Only a driver last known to need a subscription they do not have is refused during an outage.
                log.warn("Franchise unreachable and driver {} never checked; going online without the subscription check", driver.getId());
                return;
            }
            throw new GoOnlineRefusedException(SubscriptionGateConstants.SUBSCRIPTION_CHECK_UNAVAILABLE,
                    SubscriptionGateConstants.SUBSCRIPTION_CHECK_UNAVAILABLE_MESSAGE, HttpStatus.SERVICE_UNAVAILABLE);
        }
        decide(answers.save(remember(last.orElseGet(DriverSubscriptionGateEntity::new), driver, tenantId, status, now)));
    }

    private static DriverSubscriptionGateEntity remember(DriverSubscriptionGateEntity row, DriverEntity driver, String tenantId,
                                                         FranchiseSubscriptionStatus status, Instant now) {
        row.setDriverId(driver.getId());
        row.setTenantId(tenantId);
        row.setRequired(status.required());
        row.setActive(status.active());
        row.setValidUntil(status.validUntil());
        row.setBlockedReason(status.blockedReason());
        row.setCheckedAt(now);
        return row;
    }

    private static void decide(DriverSubscriptionGateEntity answer) {
        if (answer.allowsWork()) {
            return;
        }
        if (SubscriptionGateConstants.REASON_DUES_LIMIT.equals(answer.getBlockedReason())) {
            throw new GoOnlineRefusedException(SubscriptionGateConstants.SUBSCRIPTION_BLOCKED_DUES,
                    SubscriptionGateConstants.SUBSCRIPTION_BLOCKED_DUES_MESSAGE, HttpStatus.CONFLICT);
        }
        throw new GoOnlineRefusedException(SubscriptionGateConstants.SUBSCRIPTION_REQUIRED,
                SubscriptionGateConstants.SUBSCRIPTION_REQUIRED_MESSAGE, HttpStatus.CONFLICT);
    }
}
