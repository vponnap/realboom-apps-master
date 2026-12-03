package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.exception.OnlinePaymentsDisabledException;
import com.matrimonial.api.exception.PaymentTransactionNotFoundException;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.service.payment.gateway.PaymentCustomerInfo;
import com.matrimonial.api.service.payment.gateway.PaymentGatewayClient;
import com.matrimonial.api.service.payment.gateway.PaymentGatewayClientResolver;
import com.matrimonial.api.service.payment.gateway.PaymentSessionResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Orchestrates a purchase against whichever PaymentGatewayClient is currently active - the
 * actual product being purchased (a SubscriptionPlan, a CreditPack, ...) is opaque here,
 * identified only by PaymentTransaction.type + referenceId. Callers (SubscriptionService,
 * CreditService, ...) create the transaction, then act on the resulting status themselves -
 * this service never knows what "SUCCEEDED" should unlock.
 */
@Service
public class PaymentTransactionService {

    /**
     * How long an unpaid checkout stays open before a status read settles it as EXPIRED.
     * Comfortably longer than any real checkout takes, since expiring a payment the customer
     * is still in the middle of making is far worse than showing PENDING a while longer.
     */
    private static final Duration CHECKOUT_TTL = Duration.ofMinutes(30);

    private static final Set<DomainEnums.PaymentStatus> TERMINAL_STATUSES = Set.of(
            DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentStatus.FAILED,
            DomainEnums.PaymentStatus.CANCELLED, DomainEnums.PaymentStatus.EXPIRED);

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentGatewayClientResolver paymentGatewayClientResolver;
    private final boolean onlinePaymentsEnabled;

    /**
     * Online payments are off in this phase - customers pay the team directly and Ops activates
     * them (see CustomerActivationService) - so no checkout can start unless app.payments.online-enabled
     * is switched back on. The gateway code stays in place rather than being deleted.
     */
    public PaymentTransactionService(PaymentTransactionRepository paymentTransactionRepository,
                                     PaymentGatewayClientResolver paymentGatewayClientResolver,
                                     @Value("${app.payments.online-enabled:false}") boolean onlinePaymentsEnabled) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentGatewayClientResolver = paymentGatewayClientResolver;
        this.onlinePaymentsEnabled = onlinePaymentsEnabled;
    }

    /** Whether a status is final - exposed so the ops override guard uses the same definition. */
    public static boolean isTerminal(DomainEnums.PaymentStatus status) {
        return TERMINAL_STATUSES.contains(status);
    }

    public PaymentInitiationResult initiate(String profileId, DomainEnums.PaymentTransactionType type, String referenceId,
                                             BigDecimal amount, String currency, String description, PaymentCustomerInfo customer) {
        if (!onlinePaymentsEnabled) {
            throw new OnlinePaymentsDisabledException();
        }
        PaymentGatewayClient client = paymentGatewayClientResolver.resolveActive();
        Instant now = Instant.now();

        PaymentTransaction transaction = paymentTransactionRepository.save(PaymentTransaction.builder()
                .profileId(profileId)
                .type(type)
                .referenceId(referenceId)
                .amount(amount)
                .currency(currency)
                .status(DomainEnums.PaymentStatus.CREATED)
                .gatewayType(client.getGatewayType())
                .createdAt(now)
                .updatedAt(now)
                .build());

        PaymentSessionResult session = client.createPaymentSession(amount, currency, description, transaction.getId(), customer);
        transaction.setGatewayReference(session.gatewayReference());
        transaction.setStatus(DomainEnums.PaymentStatus.PENDING);
        transaction.setUpdatedAt(Instant.now());
        PaymentTransaction saved = paymentTransactionRepository.save(transaction);
        return new PaymentInitiationResult(saved, session.redirectUrl(), session.formFields(), session.clientParams(),
                completionMode(client.getGatewayType(), session));
    }

    /**
     * No-op once the transaction has already reached a terminal status - never re-processed.
     *
     * A checkout the customer simply walked away from is settled here too: the gateway is
     * always asked first (so a late payment still wins), and only a transaction the gateway
     * still won't call paid, older than CHECKOUT_TTL, becomes EXPIRED. Checked at read time
     * rather than by a scheduled sweep - the same approach Subscription takes to expiry -
     * so an abandoned attempt can't sit as PENDING in the customer's history forever.
     */
    public PaymentTransaction refreshStatus(String transactionId) {
        PaymentTransaction transaction = findOrThrow(transactionId);
        if (TERMINAL_STATUSES.contains(transaction.getStatus())) {
            return transaction;
        }

        // An offline payment has no gateway to ask - Ops settles it by hand (OfflinePaymentService).
        if (transaction.getGatewayType() == DomainEnums.PaymentGatewayType.OFFLINE) {
            return transaction;
        }

        PaymentGatewayClient client = paymentGatewayClientResolver.resolve(transaction.getGatewayType());
        DomainEnums.PaymentStatus latest = client.fetchPaymentStatus(transaction.getGatewayReference());
        if (!TERMINAL_STATUSES.contains(latest) && hasOutlivedCheckoutWindow(transaction)) {
            latest = DomainEnums.PaymentStatus.EXPIRED;
        }
        if (latest == transaction.getStatus()) {
            return transaction;
        }

        transaction.setStatus(latest);
        transaction.setUpdatedAt(Instant.now());
        return paymentTransactionRepository.save(transaction);
    }

    private boolean hasOutlivedCheckoutWindow(PaymentTransaction transaction) {
        // A row with no createdAt can't be aged, so it is never expired on that basis.
        return transaction.getCreatedAt() != null
                && transaction.getCreatedAt().plus(CHECKOUT_TTL).isBefore(Instant.now());
    }

    public PaymentTransaction findOrThrow(String transactionId) {
        return paymentTransactionRepository.findById(transactionId).orElseThrow(PaymentTransactionNotFoundException::new);
    }

    public List<PaymentTransaction> history(String profileId) {
        return paymentTransactionRepository.findByProfileIdOrderByCreatedAtDesc(profileId);
    }

    /**
     * Single place that decides how the client finishes checkout, rather than every client
     * re-deriving it from which of redirectUrl/formFields happen to be null - a guess that
     * cannot tell DEV_LOGGING's "nothing to pay" apart from Razorpay's "pay via our widget",
     * since both return a null redirectUrl. A client-SDK gateway is identified by the
     * clientParams it hands back rather than by "not DEV_LOGGING", so a new widget-style
     * gateway is recognised without touching this method; the gatewayType fallback stays
     * only so a client-SDK gateway that returns nothing at all still reads as CLIENT_SDK
     * (an unusable checkout the client refuses) rather than as AUTO_CONFIRM (a free grant).
     */
    private DomainEnums.CheckoutCompletionMode completionMode(DomainEnums.PaymentGatewayType gatewayType,
                                                              PaymentSessionResult session) {
        if (session.clientParams() != null) {
            return DomainEnums.CheckoutCompletionMode.CLIENT_SDK;
        }
        if (session.formFields() != null) {
            return DomainEnums.CheckoutCompletionMode.FORM_POST;
        }
        if (session.redirectUrl() != null) {
            return DomainEnums.CheckoutCompletionMode.REDIRECT;
        }
        return gatewayType == DomainEnums.PaymentGatewayType.DEV_LOGGING
                ? DomainEnums.CheckoutCompletionMode.AUTO_CONFIRM
                : DomainEnums.CheckoutCompletionMode.CLIENT_SDK;
    }
}
