package com.rider.customerservice.admin.service;

import com.railcab.resilient.CorrelationIdPropagation;
import com.rider.customerservice.admin.AdminCustomerConstants;
import com.rider.customerservice.admin.audit.AdminAuditEvent;
import com.rider.customerservice.admin.audit.AdminAuditPublisher;
import com.rider.customerservice.admin.dto.AdminCustomerResponse;
import com.rider.customerservice.admin.dto.BlockCustomerRequest;
import com.rider.customerservice.admin.dto.ModerationResult;
import com.rider.customerservice.admin.dto.ReactivateCustomerRequest;
import com.rider.customerservice.admin.dto.SuspendCustomerRequest;
import com.rider.customerservice.admin.dto.UnblockCustomerRequest;
import com.rider.customerservice.security.AuthPrincipal;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Staff block/unblock of customers. The status change itself is one short transaction in
 * {@link AdminCustomerService}; the domain audit event is published afterwards, outside any transaction,
 * so a slow audit service can never hold a database connection or fail the change.
 */
@Service
@RequiredArgsConstructor
public class AdminCustomerModerationService {

    private final AdminCustomerService adminCustomerService;
    private final AdminAuditPublisher auditPublisher;
    private final Clock clock;

    /** Blocks (suspends) a customer on behalf of the authenticated staff user. */
    public AdminCustomerResponse block(String customerId, BlockCustomerRequest request, AuthPrincipal actor) {
        ModerationResult result = adminCustomerService.suspendWithSnapshot(customerId,
                new SuspendCustomerRequest(request.reason(), actor.userId(), request.until()));
        publish(AdminCustomerConstants.ACTION_BLOCK, AdminCustomerConstants.BLOCK_AUDIT_PATH, customerId,
                request.reason(), result, actor);
        return result.after();
    }

    /** Unblocks (reactivates) a customer on behalf of the authenticated staff user. */
    public AdminCustomerResponse unblock(String customerId, UnblockCustomerRequest request, AuthPrincipal actor) {
        ModerationResult result = adminCustomerService.reactivateWithSnapshot(customerId,
                new ReactivateCustomerRequest(actor.userId()));
        publish(AdminCustomerConstants.ACTION_UNBLOCK, AdminCustomerConstants.UNBLOCK_AUDIT_PATH, customerId,
                request.reason(), result, actor);
        return result.after();
    }

    private void publish(String action, String path, String customerId, String reason, ModerationResult result,
                         AuthPrincipal actor) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reason", reason);
        details.put("beforeStatus", result.before().status());
        details.put("afterStatus", result.after().status());
        details.put("beforeSuspendedUntil", String.valueOf(result.before().suspendedUntil()));
        details.put("afterSuspendedUntil", String.valueOf(result.after().suspendedUntil()));
        details.put("beforeSuspensionReason", result.before().suspensionReason());
        details.put("afterSuspensionReason", result.after().suspensionReason());
        auditPublisher.publish(new AdminAuditEvent(action, actor.userId(), actor.role(), customerId,
                AdminCustomerConstants.HTTP_POST, path, clock.instant(),
                MDC.get(CorrelationIdPropagation.MDC_KEY), details,
                result.tenantId() != null ? result.tenantId() : TenantAccess.stamp()));
    }
}
