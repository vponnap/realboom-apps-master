package com.railcab.train.admin.alert;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.common.money.Money;
import com.railcab.train.admin.alert.dto.TrainAlertItem;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.reconciliation.ReconciliationConstants;
import com.railcab.train.refund.RefundConstants;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Implements {@link AdminAlertUseCase} from existing booking queries; nothing is stored. */
@Service
public class AdminAlertService implements AdminAlertUseCase {

    private final TrainBookingRepository bookings;

    /** @param bookings booking port */
    public AdminAlertService(TrainBookingRepository bookings) {
        this.bookings = bookings;
    }

    @Override
    public List<TrainAlertItem> alerts() {
        // One alert per booking and type; the map keeps the first (the most specific source is read first).
        Map<String, TrainAlertItem> byId = new LinkedHashMap<>();
        int limit = AlertConstants.PER_SOURCE_LIMIT;
        add(byId, bookings.findReconciliationQueue(ReconciliationConstants.RECON_MANUAL_REVIEW, 0, limit).content(),
                AlertConstants.TYPE_RECONCILIATION_MANUAL_REVIEW, AlertConstants.SEVERITY_CRITICAL);
        add(byId, bookings.findFailedWithCapturedPayment(limit),
                AlertConstants.TYPE_PAYMENT_CAPTURED_BOOKING_FAILED, AlertConstants.SEVERITY_CRITICAL);
        add(byId, bookings.findByRefundStatus(RefundConstants.STATUS_FAILED, limit),
                AlertConstants.TYPE_REFUND_FAILED, AlertConstants.SEVERITY_CRITICAL);
        add(byId, bookings.findStuckRefunds(limit), AlertConstants.TYPE_REFUND_STUCK, AlertConstants.SEVERITY_WARNING);
        add(byId, bookings.findFlaggedForRefund(limit), AlertConstants.TYPE_REFUND_FLAGGED, AlertConstants.SEVERITY_WARNING);

        List<TrainAlertItem> all = new ArrayList<>(byId.values());
        all.sort(Comparator.comparing((TrainAlertItem a) -> !AlertConstants.SEVERITY_CRITICAL.equals(a.severity()))
                .thenComparing(TrainAlertItem::occurredAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return all.size() > AlertConstants.MAX_ALERTS ? List.copyOf(all.subList(0, AlertConstants.MAX_ALERTS)) : all;
    }

    private static void add(Map<String, TrainAlertItem> into, List<TrainBooking> rows, String type, String severity) {
        for (TrainBooking b : rows) {
            String id = type + ":" + b.getId();
            into.putIfAbsent(id, new TrainAlertItem(id, severity, type, b.getId(), b.getClientTxnId(), b.getPnr(),
                    amountOf(b), b.getUpdatedAt() == null ? null : b.getUpdatedAt().toString()));
        }
    }

    private static Money amountOf(TrainBooking b) {
        return b.getPaidAmount() != null ? Amounts.of(b.getPaidAmount(), b.getPaidAmountCurrency())
                : Amounts.of(b.getTotalAmount(), b.getTotalAmountCurrency());
    }
}
