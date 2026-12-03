package com.railcab.train.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Fallback {@link TrainNotifier}: logs the event name only (no parameters, they hold personal data). */
@Component
@ConditionalOnProperty(name = "railcab.train.nms.enabled", havingValue = "false")
public class LoggingTrainNotifier implements TrainNotifier {
    private static final Logger log = LoggerFactory.getLogger(LoggingTrainNotifier.class);

    @Override
    public void notifyUser(Recipient recipient, Event event, Map<String, String> params) {
        log.info("train.notification.skipped event={}", event);
    }
}
