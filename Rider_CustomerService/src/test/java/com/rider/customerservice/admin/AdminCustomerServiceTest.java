package com.rider.customerservice.admin;

import com.rider.customerservice.admin.dto.AdminCustomerPage;
import com.rider.customerservice.admin.dto.AdminCustomerStatsResponse;
import com.rider.customerservice.admin.dto.ModerationResult;
import com.rider.customerservice.admin.dto.ReactivateCustomerRequest;
import com.rider.customerservice.admin.dto.SuspendCustomerRequest;
import com.rider.customerservice.admin.service.AdminCustomerService;
import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.rating.dto.DriverRatingSummaryResponse;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository.DriverRatingAggregate;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminCustomerServiceTest {

    private static final Instant NOW = Instant.parse("2026-05-15T10:00:00Z");
    private CustomerRepository repo;
    private DriverRatingFeedbackRepository ratings;
    private AdminCustomerService service;

    @BeforeEach
    void setUp() {
        repo = mock(CustomerRepository.class);
        ratings = mock(DriverRatingFeedbackRepository.class);
        service = new AdminCustomerService(repo, ratings);
        service.setClock(Clock.fixed(NOW, ZoneId.systemDefault()));
    }

    private CustomerEntity customer() {
        CustomerEntity c = CustomerEntity.builder().id("c1").name("A").tenantId("org-a").build();
        when(repo.findById("c1")).thenReturn(Optional.of(c));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        return c;
    }

    @Test
    void listCustomers_clampsPageSizeAndFilters() {
        CustomerEntity c = CustomerEntity.builder().id("c1").createdAt(LocalDateTime.of(2026, 1, 1, 0, 0)).build();
        Page<CustomerEntity> page = new PageImpl<>(List.of(c));
        when(repo.searchForAdmin(any(), any(), any())).thenReturn(page);

        AdminCustomerPage out = service.listCustomers("  " + "x".repeat(300) + " ", "suspended", -4, 5000);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<String> search = ArgumentCaptor.forClass(String.class);
        verify(repo).searchForAdmin(search.capture(), org.mockito.ArgumentMatchers.eq(AccountStatus.SUSPENDED), pageable.capture());
        assertEquals(100, search.getValue().length());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(100, pageable.getValue().getPageSize());
        assertEquals(1, out.content().size());
        assertEquals("ACTIVE", out.content().get(0).status());
        assertEquals(100, out.pageSize());
    }

    @Test
    void listCustomers_blankSearchAndAllStatusMeanNoFilter() {
        when(repo.searchForAdmin(any(), any(), any())).thenReturn(new PageImpl<>(List.of()));
        service.listCustomers(" ", "ALL", 2, 0);
        verify(repo).searchForAdmin(isNull(), isNull(), any());
        service.listCustomers(null, null, 0, 10);
    }

    @Test
    void listCustomers_unknownStatusIsRejected() {
        assertThrows(CustomerServiceException.class, () -> service.listCustomers(null, "weird", 0, 10));
        verify(repo, never()).searchForAdmin(any(), any(), any());
    }

    @Test
    void getCustomer_foundAndMissing() {
        customer();
        assertEquals("c1", service.getCustomer("c1").id());
        when(repo.findById("nope")).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.getCustomer("nope"));
    }

    @Test
    void suspend_setsStatusReasonAndReturnsBeforeAfter() {
        customer();
        Instant until = NOW.plusSeconds(86_400);
        ModerationResult r = service.suspendWithSnapshot("c1", new SuspendCustomerRequest(" fraud ", " admin-1 ", until));
        assertEquals("ACTIVE", r.before().status());
        assertEquals("SUSPENDED", r.after().status());
        assertEquals("fraud", r.after().suspensionReason());
        assertEquals("admin-1", r.after().suspendedBy());
        assertEquals(until, r.after().suspendedUntil());
        assertEquals("org-a", r.tenantId());
        assertEquals("SUSPENDED", service.suspend("c1", new SuspendCustomerRequest(null, null, null)).status());
    }

    @Test
    void suspend_nullRequestIsIndefinite() {
        customer();
        ModerationResult r = service.suspendWithSnapshot("c1", null);
        assertNull(r.after().suspendedUntil());
        assertNull(r.after().suspensionReason());
    }

    @Test
    void suspend_untilInThePastIsRejectedAndNothingSaved() {
        customer();
        assertThrows(CustomerServiceException.class,
                () -> service.suspend("c1", new SuspendCustomerRequest("r", "a", NOW.minusSeconds(5))));
        verify(repo, never()).save(any());
    }

    @Test
    void suspend_unknownCustomer() {
        when(repo.findById("zz")).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.suspend("zz", null));
    }

    @Test
    void reactivate_clearsSuspensionFields() {
        CustomerEntity c = customer();
        c.setStatus(AccountStatus.SUSPENDED);
        c.setSuspensionReason("r");
        c.setSuspendedBy("a");
        c.setSuspendedUntil(LocalDateTime.of(2027, 1, 1, 0, 0));
        ModerationResult r = service.reactivateWithSnapshot("c1", new ReactivateCustomerRequest(" adm "));
        assertEquals("SUSPENDED", r.before().status());
        assertEquals("ACTIVE", r.after().status());
        assertNull(c.getSuspensionReason());
        assertNull(c.getSuspendedUntil());
        assertEquals("ACTIVE", service.reactivate("c1", null).status());
    }

    @Test
    void stats_buildsContinuousMonthlySeriesWithCumulativeTotals() {
        when(repo.countCreatedBefore(any())).thenReturn(10L);
        when(repo.countCreatedPerMonthSince(any())).thenReturn(Map.of(YearMonth.of(2026, 4), 3L, YearMonth.of(2026, 5), 2L));
        when(repo.count()).thenReturn(15L);
        when(repo.countByStatus(AccountStatus.ACTIVE)).thenReturn(12L);
        when(repo.countByStatus(AccountStatus.SUSPENDED)).thenReturn(2L);
        when(repo.countByStatus(AccountStatus.BANNED)).thenReturn(1L);

        AdminCustomerStatsResponse s = service.stats(3);

        assertEquals(15, s.total());
        assertEquals(12, s.active());
        assertEquals(2, s.suspended());
        assertEquals(1, s.banned());
        List<AdminCustomerStatsResponse.MonthlyCount> m = s.monthly();
        assertEquals(List.of("2026-03", "2026-04", "2026-05"), m.stream().map(AdminCustomerStatsResponse.MonthlyCount::month).toList());
        assertEquals(List.of(0L, 3L, 2L), m.stream().map(AdminCustomerStatsResponse.MonthlyCount::newCustomers).toList());
        assertEquals(15L, m.get(2).cumulative());
    }

    @Test
    void stats_clampsMonthRange() {
        when(repo.countCreatedPerMonthSince(any())).thenReturn(Map.of());
        assertEquals(1, service.stats(-5).monthly().size());
        assertEquals(36, service.stats(1000).monthly().size());
    }

    @Test
    void driverRatingSummaries_handlesMissingNullAverageAndLimits() {
        assertTrue(service.driverRatingSummaries(null).isEmpty());
        assertTrue(service.driverRatingSummaries(" , ,").isEmpty());
        when(ratings.aggregateByDriverIds(any())).thenReturn(List.of(
                new DriverRatingAggregate("d1", 4.5, 10L), new DriverRatingAggregate("d2", null, 0L)));
        List<DriverRatingSummaryResponse> out = service.driverRatingSummaries("d1, d2,d3,d1");
        assertEquals(3, out.size());
        assertEquals(4.5, out.get(0).averageRating());
        assertEquals(0.0, out.get(1).averageRating());
        assertEquals(0L, out.get(2).ratingCount());
        String tooMany = IntStream.range(0, 501).mapToObj(i -> "d" + i).collect(Collectors.joining(","));
        assertThrows(CustomerServiceException.class, () -> service.driverRatingSummaries(tooMany));
    }
}
