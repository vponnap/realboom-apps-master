package com.rider.admin.payment.service;



import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.MoneyJson;
import com.rider.admin.shared.money.MoneyDefaults;
import com.rider.admin.shared.money.Amounts;
import java.math.BigDecimal;
import com.rider.admin.payment.PaymentConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.payment.PaymentServiceClient;
import com.rider.admin.payment.dto.PaymentSummaryView;
import com.rider.admin.payment.dto.PaymentTransactionView;
import com.rider.admin.payment.dto.PaymentTransitionView;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin view over ride payments; the data lives in Rider_PaymentService. */
@Service
@RequiredArgsConstructor
public class PaymentAdminService {

    private final PaymentServiceClient paymentClient;
    private final AuditService auditService;

    /**
     * @param status   a PaymentStatus name, or blank for all
     * @param userId   the customer id
     * @param gateway  a payment method / gateway name (CASH, RAZORPAY), or blank for all
     * @param fromDate inclusive lower bound: an ISO instant or a yyyy-MM-dd date
     * @param toDate   inclusive upper bound: an ISO instant or a yyyy-MM-dd date (whole day)
     */
    public PageResponse<PaymentTransactionView> list(String status, String userId, String gateway,
                                                     String fromDate, String toDate, int page, int size) {
        int safeSize = Math.min(PaymentConstants.MAX_PAGE_SIZE, Math.max(1, size));
        Map<String, Object> params = new HashMap<>();
        params.put("page", Math.max(0, page));
        params.put("size", safeSize);
        params.put("status", blankToNull(status));
        params.put("customerId", blankToNull(userId));
        params.put("method", blankToNull(gateway));
        params.put("from", bound(fromDate, false));
        params.put("to", bound(toDate, true));

        JsonNode body = paymentClient.list(params);
        List<PaymentTransactionView> content = new ArrayList<>();
        if (body != null) body.path("content").forEach(node -> content.add(toView(node)));

        PageResponse<PaymentTransactionView> result = new PageResponse<>();
        result.setContent(content);
        result.setTotalElements(body == null ? 0 : body.path("totalElements").asLong());
        result.setTotalPages(body == null ? 0 : body.path("totalPages").asInt());
        result.setCurrentPage(body == null ? 0 : body.path("currentPage").asInt());
        result.setPageSize(body == null ? safeSize : body.path("pageSize").asInt(safeSize));
        result.setFirst(result.getCurrentPage() == 0);
        result.setLast(result.getTotalPages() == 0 || result.getCurrentPage() + 1 >= result.getTotalPages());
        return result;
    }

    public PaymentTransactionView get(String paymentId) {
        JsonNode node = paymentClient.get(paymentId);
        if (node == null || node.isMissingNode() || node.isNull()) {
            throw new riderException("Payment not found", HttpStatus.NOT_FOUND);
        }
        return toView(node);
    }

    /** The payment's lifecycle, oldest step first. */
    public List<PaymentTransitionView> transitions(String paymentId) {
        JsonNode body = paymentClient.transitions(paymentId);
        List<PaymentTransitionView> steps = new ArrayList<>();
        if (body != null && body.isArray()) {
            body.forEach(n -> steps.add(new PaymentTransitionView(
                    text(n, "toStatus"), text(n, "fromStatus"), text(n, "toStatus"),
                    text(n, "source"), text(n, "reason"), text(n, "transitionedAt"))));
        }
        return steps;
    }

    /** Asks the gateway for the payment's live status, applies it, and returns the updated payment. */
    public PaymentTransactionView checkStatus(String paymentId, AuthContext auth) {
        JsonNode node = paymentClient.reconcile(paymentId);
        auditService.log(auth.getUserId(), auth.getRole(), "payment.check_status", "Payment", paymentId,
                null, null, true, null, null, null);
        return toView(node);
    }

    public PaymentSummaryView summary() {
        JsonNode body = paymentClient.summary(null, null);
        if (body == null) return new PaymentSummaryView(0, 0, 0, 0, zero(), zero(), zero(), 0);
        JsonNode counts = body.path("countByStatus");
        long success = count(counts, "CAPTURED") + count(counts, "SETTLED");
        long failed = count(counts, "FAILED") + count(counts, "CANCELLED") + count(counts, "EXPIRED");
        long pending = count(counts, "INITIATED") + count(counts, "AUTHORIZED");
        long total = body.path("totalCount").asLong();
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (JsonNode method : body.path("byMethod")) totalAmount = totalAmount.add(Amounts.orZero(Amounts.of(method, "amount")));
        String code = MoneyDefaults.currency();
        return new PaymentSummaryView(total, success, failed, pending, Money.of(totalAmount, code),
                Money.of(Amounts.orZero(Amounts.of(body, "capturedAmount")), code),
                Money.of(Amounts.orZero(Amounts.of(body, "refundedAmount")), code),
                total == 0 ? 0 : (double) success / total);
    }

    /** {@code amount} null means a full refund. */
    public PaymentTransactionView refund(String paymentId, Money amount, String reason, AuthContext auth) {
        return refund(paymentId, amount, reason, null, auth);
    }

    /**
     * Refund with an idempotency key. {@code clientKey} (the admin UI's Idempotency-Key header, one per
     * click or form submission) makes a repeat of the same action by the admin return the original refund
     * instead of refunding twice. Without one, a UUID is generated once here and reused for every
     * automatic retry of this call, which covers a timeout after commit but not a fresh click.
     */
    public PaymentTransactionView refund(String paymentId, Money amount, String reason, String clientKey, AuthContext auth) {
        if (amount != null && amount.value().signum() <= 0) {
            throw new riderException("Refund amount must be greater than zero", HttpStatus.BAD_REQUEST);
        }
        String idempotencyKey = clientKey != null && !clientKey.isBlank() ? clientKey.trim() : "adm-" + java.util.UUID.randomUUID();
        JsonNode node = paymentClient.refund(paymentId, amount, reason, auth.getUserId(), idempotencyKey);
        auditService.log(auth.getUserId(), auth.getRole(), "payment.refund", "Payment", paymentId,
                null, null, true, null, null, null);
        return toView(node);
    }

    /** A zero total in the deployment currency (the summary when Payment answers nothing). */
    private static Money zero() {
        return Money.of(BigDecimal.ZERO, MoneyDefaults.currency());
    }

    private static PaymentTransactionView toView(JsonNode n) {
        String status = text(n, "status");
        boolean refunded = "REFUNDED".equals(status) || "PARTIALLY_REFUNDED".equals(status);
        String paymentId = text(n, "paymentId");
        String method = text(n, "method");
        String gateway = text(n, "gateway");
        return new PaymentTransactionView(
                paymentId, paymentId,
                gateway != null ? gateway : method,
                text(n, "invoiceNumber"), text(n, "receiptNumber"),
                text(n, "providerPaymentId"), text(n, "providerOrderId"),
                MoneyJson.read(n, "amount", text(n, "currency") != null ? text(n, "currency") : MoneyDefaults.currency()),
                status, method,
                text(n, "rideId"), text(n, "customerId"),
                text(n, "customerName"), text(n, "customerMobile"), text(n, "customerEmail"),
                text(n, "driverId"),
                text(n, "failureReason"), refunded ? status : null,
                text(n, "createdAt"), text(n, "updatedAt"), text(n, "settledAt"));
    }

    private static long count(JsonNode counts, String status) {
        return counts.path(status).asLong();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** A bare yyyy-MM-dd becomes the start (or, for an upper bound, the end) of that UTC day. */
    private static String bound(String raw, boolean upper) {
        String value = blankToNull(raw);
        if (value == null) return null;
        if (value.length() == 10) {
            try {
                LocalDate day = LocalDate.parse(value);
                return (upper ? day.plusDays(1).atStartOfDay().minusNanos(1) : day.atStartOfDay())
                        .toInstant(ZoneOffset.UTC).toString();
            } catch (RuntimeException e) {
                throw new riderException("Invalid date: " + value, HttpStatus.BAD_REQUEST);
            }
        }
        return value;
    }
}
