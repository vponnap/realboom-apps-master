package com.railcab.train.payment;

import com.razorpay.Order;
import com.razorpay.Payment;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import com.railcab.train.common.TrainException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import jakarta.annotation.PreDestroy;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.railcab.train.payment.PaymentGatewayConstants.*;

/**
 * Razorpay implementation of {@link TrainPaymentGateway} using the {@code razorpay-java} SDK.
 *
 * <ul>
 *   <li>Every SDK call runs through the {@code razorpay} circuit breaker.</li>
 *   <li>The SDK exposes no timeout setting (it uses OkHttp defaults), so each call also runs on a worker
 *       thread and is abandoned after {@value PaymentGatewayConstants#CALL_TIMEOUT_SECONDS}s.</li>
 *   <li>Every failure becomes a {@link TrainException} with status 502; provider messages are logged
 *       (type only) but never returned to callers.</li>
 *   <li>Amounts cross the boundary as rupees ({@link BigDecimal}, scale 2) and are converted to paise exactly.</li>
 *   <li>Checkout signatures are verified locally (HMAC-SHA256 over {@code orderId|paymentId}, constant-time
 *       comparison); no network call is made.</li>
 *   <li>Refunds are idempotent on the reference: it is stored in the refund's notes and receipt, and looked
 *       up on the payment before a new refund is created.</li>
 * </ul>
 */
@Component
public class RazorpayTrainPaymentGateway implements TrainPaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(RazorpayTrainPaymentGateway.class);

    private final String keyId;
    private final String keySecret;
    private final CircuitBreaker breaker;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private volatile RazorpayClient client;

    /**
     * @param keyId     Razorpay key id ({@code railcab.train.razorpay.key-id})
     * @param keySecret Razorpay key secret ({@code railcab.train.razorpay.key-secret})
     * @param breakers  circuit breaker registry (instance {@code razorpay})
     */
    public RazorpayTrainPaymentGateway(@Value("${railcab.train.razorpay.key-id:}") String keyId,
                                       @Value("${railcab.train.razorpay.key-secret:}") String keySecret,
                                       CircuitBreakerRegistry breakers) {
        this.keyId = keyId == null ? "" : keyId.trim();
        this.keySecret = keySecret == null ? "" : keySecret.trim();
        this.breaker = breakers.circuitBreaker("razorpay");
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    @Override
    public String publicKeyId() {
        return keyId;
    }

    @Override
    public PaymentOrder createOrder(String receipt, BigDecimal amount, Map<String, String> notes) {
        long paise = toPaise(amount);
        JSONObject request = new JSONObject();
        request.put("amount", paise);
        request.put("currency", CURRENCY);
        request.put("receipt", truncate(receipt, MAX_RECEIPT_LENGTH));
        if (notes != null && !notes.isEmpty()) {
            request.put("notes", new JSONObject(notes));
        }
        Order order = call("create order", () -> client().orders.create(request));
        JSONObject json = order.toJson();
        return new PaymentOrder(json.getString("id"), fromPaise(json.optLong("amount", paise)),
                json.optString("currency", CURRENCY), json.optString("status", null));
    }

    @Override
    public GatewayPayment fetchPayment(String paymentId) {
        requireId(paymentId, "paymentId");
        Payment payment = call("fetch payment", () -> client().payments.fetch(paymentId));
        JSONObject json = payment.toJson();
        String status = json.optString("status", null);
        boolean captured = json.optBoolean("captured", false) && "captured".equalsIgnoreCase(status);
        return new GatewayPayment(json.optString("id", paymentId), json.optString("order_id", null),
                fromPaise(json.optLong("amount", 0L)), json.optString("currency", null), status, captured,
                json.optString("method", null));
    }

    @Override
    public boolean verifyCheckoutSignature(String orderId, String paymentId, String signature) {
        if (isBlank(orderId) || isBlank(paymentId) || isBlank(signature) || keySecret.isEmpty()) {
            return false;
        }
        return signatureMatches(keySecret, orderId, paymentId, signature);
    }

    @Override
    public GatewayRefund refund(String paymentId, BigDecimal amount, String refundReference) {
        requireId(paymentId, "paymentId");
        if (isBlank(refundReference)) {
            throw new TrainException("refundReference is required");
        }
        long paise = toPaise(amount);
        GatewayRefund existing = call("list refunds", () -> findExistingRefund(paymentId, refundReference));
        if (existing != null) {
            return existing;
        }
        JSONObject request = new JSONObject();
        request.put("amount", paise);
        request.put("speed", "normal");
        request.put("notes", new JSONObject(Map.of(REFUND_REFERENCE_NOTE, refundReference)));
        if (refundReference.length() <= MAX_RECEIPT_LENGTH) {
            request.put("receipt", refundReference);
        }
        Refund refund = call("create refund", () -> client().payments.refund(paymentId, request));
        return toRefund(refund.toJson(), paymentId, paise);
    }

    // ---- internals ----

    private GatewayRefund findExistingRefund(String paymentId, String refundReference) throws RazorpayException {
        JSONObject query = new JSONObject();
        query.put("count", REFUND_PAGE_SIZE);
        List<Refund> refunds = client().payments.fetchAllRefunds(paymentId, query);
        for (Refund r : refunds) {
            JSONObject json = r.toJson();
            if (refundReference.equals(referenceOf(json))) {
                return toRefund(json, paymentId, json.optLong("amount", 0L));
            }
        }
        return null;
    }

    /** The idempotency reference carried by a refund: its notes entry, else its receipt. */
    static String referenceOf(JSONObject refund) {
        Object notes = refund.opt("notes");
        if (notes instanceof JSONObject n && n.has(REFUND_REFERENCE_NOTE)) {
            return n.optString(REFUND_REFERENCE_NOTE, null);
        }
        // Razorpay returns an empty array (not an object) when a refund has no notes.
        return refund.optString("receipt", null);
    }

    private static GatewayRefund toRefund(JSONObject json, String paymentId, long fallbackPaise) {
        return new GatewayRefund(json.getString("id"), json.optString("payment_id", paymentId),
                fromPaise(json.optLong("amount", fallbackPaise)), json.optString("status", null));
    }

    /** Runs an SDK call through the circuit breaker with a hard time limit; maps every failure to 502. */
    private <T> T call(String operation, Callable<T> action) {
        try {
            return breaker.executeCallable(() -> {
                Future<T> future = executor.submit(action);
                try {
                    return future.get(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                } catch (TimeoutException e) {
                    future.cancel(true);
                    throw e;
                } catch (ExecutionException e) {
                    throw e.getCause() instanceof Exception cause ? cause : e;
                }
            });
        } catch (CallNotPermittedException e) {
            log.warn("train.razorpay.circuit_open op={}", operation);
            throw badGateway();
        } catch (TrainException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw badGateway();
        } catch (Exception e) {
            // Type only: SDK messages can contain request details.
            log.warn("train.razorpay.call_failed op={} type={}", operation, e.getClass().getSimpleName());
            throw badGateway();
        }
    }

    private static TrainException badGateway() {
        return new TrainException("Payment service unavailable, please retry", HttpStatus.BAD_GATEWAY);
    }

    private RazorpayClient client() throws RazorpayException {
        RazorpayClient local = client;
        if (local == null) {
            synchronized (this) {
                local = client;
                if (local == null) {
                    if (keyId.isEmpty() || keySecret.isEmpty()) {
                        throw new RazorpayException(NOT_CONFIGURED);
                    }
                    local = new RazorpayClient(keyId, keySecret);
                    client = local;
                }
            }
        }
        return local;
    }

    /**
     * Rupees to paise.
     *
     * @param rupees amount, rounded HALF_UP to 2 decimals
     * @return paise
     * @throws TrainException 400 when the amount is missing, not positive or too large
     */
    static long toPaise(BigDecimal rupees) {
        if (rupees == null || rupees.signum() <= 0) {
            throw new TrainException("Amount must be positive");
        }
        try {
            return rupees.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
        } catch (ArithmeticException e) {
            throw new TrainException("Invalid amount");
        }
    }

    /**
     * Paise to rupees.
     *
     * @param paise amount in paise
     * @return rupees at scale 2
     */
    static BigDecimal fromPaise(long paise) {
        return BigDecimal.valueOf(paise).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY);
    }

    /** Constant-time check of a Razorpay checkout signature. */
    static boolean signatureMatches(String secret, String orderId, String paymentId, String signature) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.trim().toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException e) {
            return false;
        }
    }

    private static void requireId(String id, String name) {
        if (isBlank(id) || id.length() > 100) {
            throw new TrainException(name + " is required");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String truncate(String s, int max) {
        return s == null ? null : (s.length() <= max ? s : s.substring(0, max));
    }
}
