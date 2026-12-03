package com.railcab.train.cancellation.repository.mongo;

import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.persistence.mongo.MongoPersistenceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MongoPersistenceTest
class TrainCancellationMongoAdapterTest {

    @Autowired
    private TrainCancellationRepository cancellations;
    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void clean() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), "train_cancellations");
    }

    private static TrainCancellation cancellation(Long bookingId, String agentCanTxnId, String refund) {
        TrainCancellation c = new TrainCancellation();
        c.setBookingId(bookingId);
        c.setClientTxnId("txn");
        c.setAgentCanTxnId(agentCanTxnId);
        c.setPsgnToken("1");
        c.setRefundAmount(new BigDecimal(refund));
        return c;
    }

    @Test
    void cancellationsSumRefundsAndListOldestFirst() {
        Long bookingId = 7L;
        assertThat(cancellations.sumRefundAmountByBookingId(bookingId)).isEqualByComparingTo("0");
        cancellations.save(cancellation(bookingId, "AG-1", "100.50"));
        TrainCancellation second = cancellation(bookingId, "AG-2", "49.50");
        second.setTdrStatus("filed");
        cancellations.save(second);
        cancellations.save(cancellation(99L, "AG-3", "5.00"));

        assertThat(cancellations.sumRefundAmountByBookingId(bookingId)).isEqualByComparingTo("150.00");
        assertThat(cancellations.findByBookingId(bookingId)).extracting(TrainCancellation::getAgentCanTxnId)
                .containsExactly("AG-1", "AG-2");
        assertThat(cancellations.countByBookingId(bookingId)).isEqualTo(2);
        assertThat(cancellations.findByAgentCanTxnId("AG-2")).isPresent();
        assertThat(cancellations.findByAgentCanTxnId("nope")).isEmpty();
        assertThat(second.getTdrStatus()).isEqualTo("FILED");
        assertThat(cancellations.findByTdrStatus("filed", 0, 10).totalElements()).isEqualTo(1);
        assertThat(cancellations.findByTdrStatus("PENDING", 0, 10).totalElements()).isEqualTo(2);
        TrainCancellation loaded = cancellations.findById(second.getId()).orElseThrow();
        assertThat(loaded.getVersion()).isNotNull();
        assertThat(loaded.getCancelledAt()).isNotNull();
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getRefundAmount()).isEqualByComparingTo("49.50");
    }

    @Test
    void tdrPageIsNewestFirstWithIdTieBreaker() {
        for (int i = 1; i <= 5; i++) {
            cancellations.save(cancellation(1L, "P-" + i, "1.00"));
        }
        var page = cancellations.findByTdrStatus("pending", 0, 2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).getId()).isGreaterThan(page.content().get(1).getId());
        assertThat(cancellations.findByTdrStatus("pending", 2, 2).content()).hasSize(1);
        assertThat(cancellations.findByTdrStatus("pending", -3, 0).content()).hasSize(1);
    }

    @Test
    void duplicateAgentCancellationIdIsRejected() {
        cancellations.save(cancellation(2L, "AG-X", "1.00"));
        assertThatThrownBy(() -> cancellations.save(cancellation(2L, "AG-X", "1.00")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void staleVersionIsRejected() {
        TrainCancellation saved = cancellations.save(cancellation(3L, "AG-V", "1.00"));
        assertThat(saved.getVersion()).isEqualTo(0L);
        TrainCancellation a = cancellations.findById(saved.getId()).orElseThrow();
        TrainCancellation b = cancellations.findById(saved.getId()).orElseThrow();
        a.setTdrStatus("FILED");
        cancellations.save(a);
        assertThat(a.getVersion()).isEqualTo(1L);
        b.setTdrStatus("REJECTED");
        assertThatThrownBy(() -> cancellations.save(b)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void cancellationKeepsTheAdminReason() {
        TrainCancellation c = cancellation(5L, "AG-R", "1.00");
        c.setCancelReason("customer called");
        c.setCreatedBy("adm1");
        cancellations.save(c);

        TrainCancellation loaded = cancellations.findByAgentCanTxnId("AG-R").orElseThrow();
        assertThat(loaded.getCancelReason()).isEqualTo("customer called");
        assertThat(loaded.getCreatedBy()).isEqualTo("adm1");
    }
}
