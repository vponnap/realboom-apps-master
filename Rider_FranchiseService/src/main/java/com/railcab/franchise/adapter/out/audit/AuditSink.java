package com.railcab.franchise.adapter.out.audit;

import java.util.List;

/** Port: delivers a batch of events to the central audit service. */
interface AuditSink {

    /**
     * Sends the batch.
     *
     * @param events events to deliver, never empty
     * @throws RuntimeException when the audit service did not accept the batch (the caller keeps the events for a retry)
     */
    void send(List<AuditEvent> events);
}
