package com.railcab.reports.configuration.observability;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ApplicationLifecycleLogger {

    @EventListener
    public void onStarted(ApplicationStartedEvent event) {
        log.info("[LIFECYCLE] ApplicationStartedEvent fired");
    }

    @EventListener
    public void onReady(ApplicationReadyEvent event) {
        log.info("[LIFECYCLE] ApplicationReadyEvent fired");
    }

    @EventListener
    public void onFailed(ApplicationFailedEvent event) {
        log.error("[LIFECYCLE] ApplicationFailedEvent fired", event.getException());
    }
}
