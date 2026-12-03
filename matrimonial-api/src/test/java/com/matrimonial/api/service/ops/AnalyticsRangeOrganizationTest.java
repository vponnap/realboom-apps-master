package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AnalyticsTimeSeriesResponse;
import com.matrimonial.api.repository.AuditLogRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The date-range charts of a staff member count only their own organization's members and what they did. */
class AnalyticsRangeOrganizationTest {
    private final UserRepository users = mock(UserRepository.class);
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final OrganizationVisibility visibility = mock(OrganizationVisibility.class);
    private final AnalyticsRangeService service = new AnalyticsRangeService(users, profiles, mock(InterestRepository.class),
            mock(MutualMatchRepository.class), messages, mock(PaymentTransactionRepository.class), mock(RefundRepository.class),
            mock(ReportRepository.class), mock(SubscriptionRepository.class), mock(AuditLogRepository.class), visibility, Clock.systemUTC());

    private static User user(String id, String tenant) {
        return User.builder().id(id).tenantId(tenant).createdAt(Instant.parse("2026-10-10T10:00:00Z")).build();
    }

    private double total(AnalyticsTimeSeriesResponse response, String key) {
        return response.getSeries().stream().filter(s -> key.equals(s.getKey())).findFirst().orElseThrow()
                .numbers().stream().mapToDouble(BigDecimal::doubleValue).sum();
    }

    @Test
    void signupsAndMessagesOfOtherOrganizationsAreNotCounted() {
        when(visibility.restrictedTenant()).thenReturn(Optional.of("org-a"));
        for (DomainEnums.AccountStatus status : DomainEnums.AccountStatus.values()) {
            when(users.findByAccountStatus(status)).thenReturn(status == DomainEnums.AccountStatus.ACTIVE
                    ? List.of(user("a1", "org-a"), user("b1", "org-b")) : List.of());
        }
        for (DomainEnums.ReviewStatus status : DomainEnums.ReviewStatus.values()) {
            when(profiles.findByReviewStatus(status)).thenReturn(List.<Profile>of());
        }
        when(users.findCreatedBetween(any(), any())).thenReturn(List.of(user("a1", "org-a"), user("b1", "org-b")));
        when(profiles.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(messages.countSentBetween(any(), any())).thenReturn(40L);

        AnalyticsTimeSeriesResponse response = service.timeSeries(Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-17T00:00:00Z"), "DAY");

        assertThat(total(response, "signups")).isEqualTo(1.0);
        assertThat(total(response, "messagesSent")).isZero();
    }
}
