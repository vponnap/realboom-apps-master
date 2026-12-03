package com.railcab.franchise.adapter.out.nms;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.SubscriptionReminderNotifier;

/**
 * {@link SubscriptionReminderNotifier} through NMS ({@code DRIVER_SUBSCRIPTION_REMINDER}, in-app and push to the driver). The message
 * id is made from the subscription and the period end, so a reminder sent twice for the same period is dropped by NMS. It carries its
 * origin: this service, the event, the organization, the subscription as the entity and the correlation id (no triggering user: the
 * reminder job sends it). It goes on the bounded notification executor; one that cannot be queued is logged and dropped.
 */
@Component
class NmsSubscriptionReminderNotifier implements SubscriptionReminderNotifier {

    private static final Logger log = LoggerFactory.getLogger(NmsSubscriptionReminderNotifier.class);

    private final NmsClient nms;
    private final Executor executor;

    NmsSubscriptionReminderNotifier(NmsClient nms, @Qualifier("franchiseNotificationExecutor") Executor executor) {
        this.nms = nms;
        this.executor = executor;
    }

    @Override
    public void periodEnding(DriverSubscription subscription, DriverSubscriptionPlan renewalPlan) {
        String event = NmsConstants.EVENT_DRIVER_SUBSCRIPTION_REMINDER;
        Map<String, String> variables = Map.of(
                NmsConstants.VAR_PLAN_NAME, renewalPlan.name(),
                NmsConstants.VAR_PERIOD_END, String.valueOf(subscription.currentPeriodEnd()),
                NmsConstants.VAR_PRICE, renewalPlan.price().toPlainString(),
                NmsConstants.VAR_CURRENCY, renewalPlan.currency(),
                NmsConstants.VAR_AUTO_RENEW, String.valueOf(subscription.autoRenew()));
        String messageId = NmsConstants.MESSAGE_ID_PREFIX + ":" + event + ":" + subscription.id() + ":" + subscription.currentPeriodEnd();
        NmsNotification notification = new NmsNotification(messageId, new NmsNotification.Request(event, variables, null, null, null,
                NmsConstants.DRIVER_REMINDER_CHANNELS, NmsConstants.SOURCE_SERVICE, event, subscription.tenantId(), null,
                NmsConstants.ENTITY_TYPE_DRIVER_SUBSCRIPTION, subscription.id(), MDC.get(NmsConstants.CORRELATION_MDC_KEY),
                List.of(subscription.driverUserId())));
        try {
            executor.execute(() -> nms.send(notification));
        } catch (RejectedExecutionException e) {
            log.warn("Subscription reminder dropped, the notification queue is full: tenant={}, subscription={}", subscription.tenantId(),
                    subscription.id());
        }
    }
}
