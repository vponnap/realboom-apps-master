package com.railcab.train.persistence;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainDashboardTodayStats;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import com.railcab.train.reportjob.ReportJobFormat;
import com.railcab.train.reportjob.ReportJobKind;
import com.railcab.train.reportjob.ReportJobStatus;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.repository.TravelUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Organization separation of Train data, run against both persistence backends (the SQL and the MongoDB subclasses
 * supply the Spring context): records are stamped with the caller's organization, another organization's records look
 * absent, a user without an organization sees only unowned records, and a caller with no principal (a job, a signed
 * link) sees everything. Commission rates are configuration: an organization's own rate wins over the shared one.
 */
public abstract class AbstractTenancyScenarios {

    @Autowired
    protected TrainBookingRepository bookings;
    @Autowired
    protected TrainCancellationRepository cancellations;
    @Autowired
    protected TravelUserRepository travelUsers;
    @Autowired
    protected IrctcAccountRepository accounts;
    @Autowired
    protected ReportJobRepository reportJobs;
    @Autowired
    protected TrainClassCommissionRepository commissions;

    /**
     * Empties the collections/tables the scenarios use. (A @Transactional rollback is not used: Spring looks for the
     * annotation on the class that declares the test method, and these tests live in this shared base class.)
     */
    protected abstract void reset();

    @BeforeEach
    void cleanBefore() {
        SecurityContextHolder.clearContext();
        reset();
    }

    @AfterEach
    void cleanAfter() {
        SecurityContextHolder.clearContext();
        reset();
    }

    /** A user whose session is in organization {@code tenantId} (null = a session without one). */
    protected static void callerIs(String tenantId) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("u1", null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        auth.setDetails(tenantId);
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    protected static void serviceIs() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("svc", null,
                List.of(new SimpleGrantedAuthority("ROLE_SERVICE"))));
    }

    protected static TrainBooking booking(String userId, String clientTxnId) {
        TrainBooking b = new TrainBooking();
        b.setUserId(userId);
        b.setIrctcUserLogin("login_" + userId);
        b.setClientTxnId(clientTxnId);
        b.setTrainNo("12345");
        b.setTrainName("Test Express");
        b.setFromStn("NDLS");
        b.setToStn("BCT");
        b.setBoardingPoint("NDLS");
        b.setJourneyDate(LocalDate.of(2030, 1, 15));
        b.setJClass("3A");
        b.setJQuota("GN");
        b.setPassengers("[{\"name\":\"A\"}]");
        b.setTotalAmount(new BigDecimal("100.00"));
        return b;
    }

    private void seedBookings() {
        callerIs("org-a");
        bookings.saveAndFlush(booking("shared-user", "A1"));
        callerIs("org-b");
        bookings.saveAndFlush(booking("shared-user", "B1"));
        callerIs(null);
        bookings.saveAndFlush(booking("shared-user", "N1"));
        SecurityContextHolder.clearContext();
        bookings.saveAndFlush(booking("shared-user", "L1")); // no caller: stored without an organization
    }

    @Test
    void bookingsAreStampedWithTheCallersOrganization() {
        seedBookings();

        SecurityContextHolder.clearContext();
        assertThat(bookings.findByClientTxnId("A1").orElseThrow().getTenantId()).isEqualTo("org-a");
        assertThat(bookings.findByClientTxnId("B1").orElseThrow().getTenantId()).isEqualTo("org-b");
        assertThat(bookings.findByClientTxnId("N1").orElseThrow().getTenantId()).isNull();
        assertThat(bookings.findByClientTxnId("L1").orElseThrow().getTenantId()).isNull();
    }

    @Test
    void anOrganizationSeesItsOwnAndUnownedBookingsOnly() {
        seedBookings();

        callerIs("org-a");
        assertThat(bookings.findByClientTxnId("A1")).isPresent();
        assertThat(bookings.findByClientTxnId("L1")).isPresent();
        assertThat(bookings.findByClientTxnId("B1")).isEmpty();
        assertThat(bookings.findByClientTxnIdAndUserId("B1", "shared-user")).isEmpty();
        assertThat(bookings.findByUserId("shared-user", 0, 20).content()).extracting(TrainBooking::getClientTxnId)
                .containsExactlyInAnyOrder("A1", "N1", "L1");
        assertThat(bookings.searchForAdmin(TrainBookingAdminFilter.none(), 0, 20).content())
                .extracting(TrainBooking::getClientTxnId).containsExactlyInAnyOrder("A1", "N1", "L1");
        assertThat(bookings.searchForAdmin(TrainBookingAdminFilter.none(), 0, 20).totalElements()).isEqualTo(3);
        assertThat(bookings.findAllForAdmin(TrainBookingAdminFilter.none(), 50)).hasSize(3);
        TrainBooking own = bookings.findByClientTxnId("A1").orElseThrow();
        assertThat(bookings.findById(own.getId())).isPresent();
        assertThat(bookings.findById(bookings.findByClientTxnId("L1").orElseThrow().getId())).isPresent();

        callerIs("org-b");
        assertThat(bookings.findByClientTxnId("A1")).isEmpty();
        assertThat(bookings.findById(own.getId())).isEmpty();
        assertThat(bookings.searchForAdmin(TrainBookingAdminFilter.none(), 0, 20).content())
                .extracting(TrainBooking::getClientTxnId).containsExactlyInAnyOrder("B1", "N1", "L1");
    }

    @Test
    void aUserWithoutAnOrganizationSeesUnownedBookingsOnlyAndNoCallerSeesAll() {
        seedBookings();

        callerIs(null);
        assertThat(bookings.searchForAdmin(TrainBookingAdminFilter.none(), 0, 20).content())
                .extracting(TrainBooking::getClientTxnId).containsExactlyInAnyOrder("N1", "L1");
        assertThat(bookings.findByClientTxnId("A1")).isEmpty();

        serviceIs();
        assertThat(bookings.searchForAdmin(TrainBookingAdminFilter.none(), 0, 20).totalElements()).isEqualTo(4);

        SecurityContextHolder.clearContext();
        assertThat(bookings.searchForAdmin(TrainBookingAdminFilter.none(), 0, 20).totalElements()).isEqualTo(4);
        assertThat(bookings.findByClientTxnId("B1")).isPresent();
    }

    @Test
    void dashboardAndStatusCountsAreLimitedToTheCallersOrganization() {
        seedBookings();
        OffsetDateTime from = OffsetDateTime.now().minusDays(1);

        callerIs("org-a");
        TrainDashboardTodayStats a = bookings.findTodayStats(from);
        assertThat(a.total()).isEqualTo(3);
        assertThat(bookings.countDistinctUsersSince(from)).isEqualTo(1);
        assertThat(bookings.countByIrctcBookingStatus().stream().mapToLong(r -> r.count()).sum()).isEqualTo(3);
        assertThat(bookings.findTrendSince(from)).hasSize(3);
        assertThat(bookings.findClassDistributionBetween(from, OffsetDateTime.now().plusDays(1)).stream()
                .mapToLong(r -> r.count()).sum()).isEqualTo(3);

        callerIs(null);
        assertThat(bookings.findTodayStats(from).total()).isEqualTo(2);

        SecurityContextHolder.clearContext();
        assertThat(bookings.findTodayStats(from).total()).isEqualTo(4);
    }

    @Test
    void ticketTabsAndReconciliationListsRespectTheOrganization() {
        callerIs("org-a");
        TrainBooking own = booking("tab-user", "TAB-A");
        own.setLocalPaymentStatus("PAID");
        bookings.saveAndFlush(own);
        callerIs("org-b");
        TrainBooking other = booking("tab-user", "TAB-B");
        other.setLocalPaymentStatus("PAID");
        bookings.saveAndFlush(other);

        callerIs("org-a");
        assertThat(bookings.findUpcomingForUser("tab-user", LocalDate.of(2029, 1, 1), List.of("CANCELLED"), 0, 20))
                .extracting(TrainBooking::getClientTxnId).containsExactly("TAB-A");
        assertThat(bookings.findStuckRefunds(20)).extracting(TrainBooking::getClientTxnId).containsExactly("TAB-A");

        SecurityContextHolder.clearContext();
        assertThat(bookings.findStuckRefunds(20)).hasSize(2);
    }

    @Test
    void cancellationsAreStampedAndHiddenFromOtherOrganizations() {
        callerIs("org-a");
        TrainCancellation c = new TrainCancellation();
        c.setBookingId(1L);
        c.setClientTxnId("A1");
        c.setAgentCanTxnId("CAN-A");
        c.setPsgnToken("1");
        c.setTdrStatus("PENDING");
        c.setRefundAmount(new BigDecimal("10.00"));
        cancellations.save(c);
        assertThat(c.getTenantId()).isEqualTo("org-a");

        assertThat(cancellations.findByAgentCanTxnId("CAN-A")).isPresent();
        assertThat(cancellations.findByTdrStatus("PENDING", 0, 10).totalElements()).isEqualTo(1);
        callerIs("org-b");
        assertThat(cancellations.findByAgentCanTxnId("CAN-A")).isEmpty();
        assertThat(cancellations.findById(c.getId())).isEmpty();
        assertThat(cancellations.findByTdrStatus("PENDING", 0, 10).totalElements()).isZero();
        assertThat(cancellations.findTdrFilings("CAN", null, 0, 10).totalElements()).isZero();
        callerIs("org-a");
        assertThat(cancellations.findTdrFilings("CAN", null, 0, 10).totalElements()).isEqualTo(1);
    }

    @Test
    void savedPassengersAreSeparatedPerOrganization() {
        callerIs("org-a");
        travelUsers.save(traveller("u-1", "Asha"));
        callerIs("org-b");
        travelUsers.save(traveller("u-1", "Bala"));

        callerIs("org-a");
        assertThat(travelUsers.findByUserId("u-1")).extracting(TravelUser::getFullName).containsExactly("Asha");
        assertThat(travelUsers.countByUserId("u-1")).isEqualTo(1);
        assertThat(travelUsers.searchForAdmin(null, null, 0, 20).totalElements()).isEqualTo(1);
        Long ashaId = travelUsers.findByUserId("u-1").get(0).getId();
        callerIs("org-b");
        assertThat(travelUsers.findById(ashaId)).isEmpty();
        assertThat(travelUsers.findByIdAndUserId(ashaId, "u-1")).isEmpty();
        assertThat(travelUsers.findByUserId("u-1")).extracting(TravelUser::getFullName).containsExactly("Bala");
    }

    private static TravelUser traveller(String userId, String name) {
        TravelUser t = new TravelUser();
        t.setUserId(userId);
        t.setFullName(name);
        t.setAge(30);
        t.setGender("F");
        return t;
    }

    @Test
    void linkedIrctcAccountsAreSeparatedPerOrganization() {
        callerIs("org-a");
        IrctcAccount a = new IrctcAccount();
        a.setUserId("u-1");
        a.setIrctcUserLogin("login-a");
        accounts.save(a);
        assertThat(a.getTenantId()).isEqualTo("org-a");

        assertThat(accounts.findByUserId("u-1")).hasSize(1);
        assertThat(accounts.countByStatus().stream().mapToLong(r -> r.count()).sum()).isEqualTo(1);
        callerIs("org-b");
        assertThat(accounts.findByUserId("u-1")).isEmpty();
        assertThat(accounts.findById(a.getId())).isEmpty();
        assertThat(accounts.findByUserIdAndIrctcUserLogin("u-1", "login-a")).isEmpty();
        assertThat(accounts.countByStatus()).isEmpty();
        assertThat(accounts.searchForAdmin(null, null, 0, 20).totalElements()).isZero();
        assertThat(accounts.countDistinctUsers()).isZero();
        SecurityContextHolder.clearContext();
        assertThat(accounts.countDistinctUsers()).isEqualTo(1);
    }

    @Test
    void reportJobsAreStampedAndOnlyVisibleInTheirOrganization() {
        callerIs("org-a");
        ReportJob job = new ReportJob();
        job.setKind(ReportJobKind.TDR);
        job.setFormat(ReportJobFormat.CSV);
        job.setFromDate(LocalDate.of(2030, 1, 1));
        job.setToDate(LocalDate.of(2030, 1, 31));
        job.setGrouping("monthly");
        job.setStatus(ReportJobStatus.QUEUED);
        job.setRequestedBy("u-1");
        job.setCreatedAt(OffsetDateTime.now());
        job.setUpdatedAt(OffsetDateTime.now());
        reportJobs.save(job);
        assertThat(job.getTenantId()).isEqualTo("org-a");

        assertThat(reportJobs.findById(job.getId())).isPresent();
        assertThat(reportJobs.findByRequestedBy("u-1", 0, 10).totalElements()).isEqualTo(1);
        callerIs("org-b");
        assertThat(reportJobs.findById(job.getId())).isEmpty();
        assertThat(reportJobs.findByRequestedBy("u-1", 0, 10).totalElements()).isZero();
        // The runner executes on another thread with the requester's scope, not the caller's.
        assertThat(TenantAccess.callAs(TenantAccess.userScope("org-a"), () -> reportJobs.findById(job.getId()))).isPresent();
        SecurityContextHolder.clearContext();
        assertThat(reportJobs.findById(job.getId())).isPresent();
    }

    private TrainClassCommission rate(String classCode, String value) {
        TrainClassCommission c = new TrainClassCommission();
        c.setClassCode(classCode);
        c.setCommissionType("percentage");
        c.setCommissionValue(new BigDecimal(value));
        return c;
    }

    @Test
    void anOrganizationsOwnCommissionRateWinsOverTheSharedRate() {
        callerIs(null);
        commissions.save(rate("SL", "5"));
        commissions.save(rate("3A", "7"));
        callerIs("org-a");
        commissions.save(rate("SL", "9"));

        callerIs("org-a");
        assertThat(commissions.findByClassCode("SL").orElseThrow().getCommissionValue()).isEqualByComparingTo("9");
        assertThat(commissions.findByClassCode("3A").orElseThrow().getCommissionValue()).isEqualByComparingTo("7");
        assertThat(commissions.findAllOrderByClassCode()).extracting(TrainClassCommission::getClassCode)
                .containsExactly("3A", "SL");
        assertThat(commissions.findAllOrderByClassCode().get(1).getCommissionValue()).isEqualByComparingTo("9");
        assertThat(commissions.existsByClassCode("SL")).isTrue();
        assertThat(commissions.existsByClassCode("3A")).isFalse();

        callerIs("org-b");
        assertThat(commissions.findByClassCode("SL").orElseThrow().getCommissionValue()).isEqualByComparingTo("5");
        assertThat(commissions.findAllOrderByClassCode()).hasSize(2);
        assertThat(commissions.existsByClassCode("SL")).isFalse();

        callerIs(null);
        assertThat(commissions.findByClassCode("SL").orElseThrow().getCommissionValue()).isEqualByComparingTo("5");
        assertThat(commissions.existsByClassCode("SL")).isTrue();
        SecurityContextHolder.clearContext();
        assertThat(commissions.findByClassCode("SL").orElseThrow().getCommissionValue()).isEqualByComparingTo("5");
    }
}
