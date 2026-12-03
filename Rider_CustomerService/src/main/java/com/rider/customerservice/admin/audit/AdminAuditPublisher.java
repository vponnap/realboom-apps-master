package com.rider.customerservice.admin.audit;

/**
 * Port for reporting business actions taken by staff to the central audit trail. Implementations are
 * best-effort: they must never throw into the caller or block a transaction.
 */
public interface AdminAuditPublisher {

    /** Reports one domain action; failures are logged by the implementation, never rethrown. */
    void publish(AdminAuditEvent event);
}
