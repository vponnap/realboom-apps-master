package com.railcab.train.cancellation.repository;

import com.railcab.train.cancellation.persistence.TrainCancellationCurrencies;
import com.railcab.train.config.TrainMoneyProperties;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.SearchPatterns;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** JPA implementation of {@link TrainCancellationRepository}; active when {@code railcab.train.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class TrainCancellationJpaAdapter implements TrainCancellationRepository {

    private final TrainCancellationJpaRepository jpa;
    private final TrainMoneyProperties money;

    /**
     * Creates the adapter.
     *
     * @param jpa   the Spring Data repository
     * @param money the currency for a new amount (railcab.train.currency)
     */
    public TrainCancellationJpaAdapter(TrainCancellationJpaRepository jpa, TrainMoneyProperties money) {
        this.jpa = jpa;
        this.money = money;
    }

    @Override
    public TrainCancellation save(TrainCancellation cancellation) {
        if (cancellation.getId() == null && cancellation.getTenantId() == null) {
            cancellation.setTenantId(TenantAccess.stamp());
        }
        TrainCancellationCurrencies.fill(cancellation, money.getCurrency());
        return jpa.save(cancellation);
    }

    @Override
    public Optional<TrainCancellation> findById(Long id) {
        return jpa.findById(id).filter(c -> TenantAccess.canSee(c.getTenantId()));
    }

    @Override
    public Optional<TrainCancellation> findByAgentCanTxnId(String agentCanTxnId) {
        return jpa.findByAgentCanTxnId(agentCanTxnId).filter(c -> TenantAccess.canSee(c.getTenantId()));
    }

    @Override
    public List<TrainCancellation> findByBookingId(Long bookingId) {
        return jpa.findByBookingIdOrderByCancelledAtAscIdAsc(bookingId).stream()
                .filter(c -> TenantAccess.canSee(c.getTenantId())).toList();
    }

    @Override
    public long countByBookingId(Long bookingId) {
        return jpa.countByBookingId(bookingId);
    }

    @Override
    public BigDecimal sumRefundAmountByBookingId(Long bookingId) {
        return jpa.sumRefundAmountByBookingId(bookingId);
    }

    @Override
    public PageResult<TrainCancellation> findTdrFilings(String idPrefix, String tdrStatus, int page, int size) {
        String status = tdrStatus == null ? null : SearchPatterns.upper(tdrStatus);
        return PageResult.from(jpa.findTdrFilings(idPrefix + "%", status, PageRequests.of(page, size)));
    }

    @Override
    public PageResult<TrainCancellation> findByTdrStatus(String tdrStatus, int page, int size) {
        return PageResult.from(jpa.findByTdrStatus(SearchPatterns.upper(tdrStatus), PageRequests.of(page, size)));
    }
}
