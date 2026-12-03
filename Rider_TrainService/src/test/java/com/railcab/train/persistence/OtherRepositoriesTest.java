package com.railcab.train.persistence;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.repository.TravelUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PersistenceTest
class OtherRepositoriesTest {

    @Autowired
    private TrainBookingRepository bookings;
    @Autowired
    private TrainCancellationRepository cancellations;
    @Autowired
    private TrainClassCommissionRepository commissions;
    @Autowired
    private IrctcAccountRepository accounts;
    @Autowired
    private TravelUserRepository travellers;

    @Test
    void cancellationsSumRefundsAndListOldestFirst() {
        TrainBooking b = bookings.saveAndFlush(Fixtures.booking("u", "C-1"));
        assertThat(cancellations.sumRefundAmountByBookingId(b.getId())).isEqualByComparingTo("0");
        cancellations.save(Fixtures.cancellation(b.getId(), "AG-1", "100.50"));
        TrainCancellation second = Fixtures.cancellation(b.getId(), "AG-2", "49.50");
        second.setTdrStatus("FILED");
        cancellations.save(second);

        assertThat(cancellations.sumRefundAmountByBookingId(b.getId())).isEqualByComparingTo("150.00");
        assertThat(cancellations.findByBookingId(b.getId())).extracting(TrainCancellation::getAgentCanTxnId)
                .containsExactly("AG-1", "AG-2");
        assertThat(cancellations.countByBookingId(b.getId())).isEqualTo(2);
        assertThat(cancellations.findByAgentCanTxnId("AG-2")).isPresent();
        assertThat(cancellations.findByTdrStatus("filed", 0, 10).totalElements()).isEqualTo(1);
        assertThat(cancellations.findByTdrStatus("PENDING", 0, 10).totalElements()).isEqualTo(1);
        assertThat(cancellations.findById(second.getId()).orElseThrow().getVersion()).isNotNull();
    }

    @Test
    void duplicateAgentCancellationIdIsRejected() {
        TrainBooking b = bookings.saveAndFlush(Fixtures.booking("u", "C-2"));
        cancellations.save(Fixtures.cancellation(b.getId(), "AG-X", "1.00"));
        assertThatThrownBy(() -> cancellations.save(Fixtures.cancellation(b.getId(), "AG-X", "1.00")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void commissionsAreUniquePerClassAndOrdered() {
        commissions.save(commission("SL", "2.000"));
        commissions.save(commission("3A", "1.500"));
        assertThat(commissions.findAllOrderByClassCode()).extracting(TrainClassCommission::getClassCode)
                .containsExactly("3A", "SL");
        assertThat(commissions.findByClassCode("SL").orElseThrow().getCommissionValue()).isEqualByComparingTo("2");
        assertThat(commissions.existsByClassCode("3A")).isTrue();
        // A class has one rate per organization (the shared rates are kept unique by a partial index on PostgreSQL).
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(orgUser("org-x"));
        try {
            commissions.save(commission("SL", "4.000"));
            assertThatThrownBy(() -> {
                commissions.save(commission("SL", "9.000"));
                // IDENTITY ids insert immediately, but flush defensively
                commissions.findAllOrderByClassCode();
            }).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

    private static org.springframework.security.authentication.UsernamePasswordAuthenticationToken orgUser(String tenantId) {
        var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("u1", null, java.util.List.of());
        auth.setDetails(tenantId);
        return auth;
    }

    @Test
    void irctcAccountConstraintsAndLookups() {
        IrctcAccount first = accounts.save(Fixtures.account("u1", "rail_user"));
        first.setIsPrimary(true);
        accounts.save(first);
        IrctcAccount second = accounts.save(Fixtures.account("u1", "other_login"));

        assertThat(accounts.findByUserIdExcludingStatus("u1", "deleted")).extracting(IrctcAccount::getId)
                .containsExactly(first.getId(), second.getId());
        assertThat(accounts.findPrimaryByUserIdExcludingStatus("u1", "DELETED")).isPresent();
        assertThat(accounts.findFirstByUserIdAndStatus("u1", "active").orElseThrow().getId()).isEqualTo(first.getId());
        assertThat(accounts.findByIdAndUserIdExcludingStatus(first.getId(), "u2", "DELETED")).isEmpty();
        assertThat(accounts.findByUserIdAndIrctcUserLogin("u1", "other_login")).isPresent();
        assertThat(accounts.findLinkedByIrctcUserLogin("RAIL_USER", "DELETED")).isPresent();
        assertThat(accounts.clearPrimaryForUser("u1")).isEqualTo(1);
        assertThat(accounts.findPrimaryByUserIdExcludingStatus("u1", "DELETED")).isEmpty();
        assertThat(accounts.countDistinctUsers()).isEqualTo(1);

        IrctcAccount reloaded = accounts.findById(second.getId()).orElseThrow();
        reloaded.setStatus("DELETED");
        accounts.save(reloaded);
        assertThat(accounts.findLinkedByIrctcUserLogin("other_login", "DELETED")).isEmpty();
        assertThat(accounts.countByStatus()).hasSize(2);
        assertThat(accounts.searchForAdmin("deleted", null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(accounts.searchForAdmin(null, "RAIL", 0, 10).totalElements()).isEqualTo(1);
        assertThat(accounts.searchForAdmin(null, null, 0, 10).totalElements()).isEqualTo(2);

        // Last: a failed insert leaves the shared test session unusable.
        assertThatThrownBy(() -> accounts.save(Fixtures.account("u1", "rail_user")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void travelUsersAreOwnedAndFilterable() {
        TravelUser a = travellers.save(Fixtures.traveller("u1", "Asha Rao", "F"));
        travellers.save(Fixtures.traveller("u1", "Bala Iyer", "Male"));
        travellers.save(Fixtures.traveller("u2", "Chitra Das", "Other"));

        assertThat(travellers.findByUserId("u1")).extracting(TravelUser::getFullName)
                .containsExactly("Asha Rao", "Bala Iyer");
        assertThat(travellers.countByUserId("u1")).isEqualTo(2);
        assertThat(travellers.findByIdAndUserId(a.getId(), "u2")).isEmpty();
        assertThat(travellers.findByIdAndUserId(a.getId(), "u1")).isPresent();
        assertThat(travellers.searchForAdmin("Female", null, 0, 10).content()).extracting(TravelUser::getFullName)
                .containsExactly("Asha Rao");
        assertThat(travellers.searchForAdmin("Male", null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(travellers.searchForAdmin("Other", null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(travellers.searchForAdmin("All", null, 0, 10).totalElements()).isEqualTo(3);
        assertThat(travellers.searchForAdmin(null, "iyer", 0, 10).totalElements()).isEqualTo(1);
        travellers.deleteById(a.getId());
        assertThat(travellers.findById(a.getId())).isEmpty();
    }

    private static TrainClassCommission commission(String code, String value) {
        TrainClassCommission c = new TrainClassCommission();
        c.setClassCode(code);
        c.setCommissionValue(new BigDecimal(value));
        return c;
    }

    @Test
    void cancellationKeepsTheAdminReason() {
        TrainBooking b = bookings.saveAndFlush(Fixtures.booking("u", "C-REASON"));
        TrainCancellation c = Fixtures.cancellation(b.getId(), "AG-R", "1.00");
        c.setCancelReason("customer called");
        c.setCreatedBy("adm1");
        cancellations.save(c);

        TrainCancellation loaded = cancellations.findByAgentCanTxnId("AG-R").orElseThrow();
        assertThat(loaded.getCancelReason()).isEqualTo("customer called");
        assertThat(loaded.getCreatedBy()).isEqualTo("adm1");
    }
}
