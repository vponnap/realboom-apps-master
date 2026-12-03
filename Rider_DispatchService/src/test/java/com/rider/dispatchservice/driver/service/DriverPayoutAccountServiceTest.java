package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.dto.PayoutAccountRequest;
import com.rider.dispatchservice.driver.dto.PayoutAccountResponse;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;
import com.rider.dispatchservice.driver.repository.DriverPayoutAccountRepository;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.security.AuthPrincipal;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DriverPayoutAccountServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 8, 10, 0);
    private static final AuthPrincipal DRIVER_1 = new AuthPrincipal("d1", "DRIVER", "org-a");
    private static final AuthPrincipal STAFF = new AuthPrincipal("admin-1", "ADMIN", "org-a");

    private final DriverPayoutAccountRepository accounts = mock(DriverPayoutAccountRepository.class);
    private final DriverRepository drivers = mock(DriverRepository.class);
    private final DriverPayoutAccountService service = new DriverPayoutAccountService(accounts, drivers, CLOCK);

    private static DriverEntity driver(String id, String tenant) {
        return DriverEntity.builder().id(id).name("Driver").tenantId(tenant).build();
    }

    private static PayoutAccountRequest request(String number) {
        PayoutAccountRequest request = new PayoutAccountRequest();
        request.setAccountHolderName("Ravi Kumar");
        request.setAccountNumber(number);
        request.setIfscCode("hdfc0001234");
        request.setBankName("HDFC Bank");
        return request;
    }

    @Test
    void driverCreatesOwnAccountStampedWithTheDriversOrganizationAndGetsItMasked() {
        when(drivers.findById("d1")).thenReturn(Optional.of(driver("d1", "org-a")));
        when(accounts.findByDriverId("d1")).thenReturn(Optional.empty());
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PayoutAccountResponse response = service.upsert(DRIVER_1, "d1", request("123456789012"));

        ArgumentCaptor<DriverPayoutAccountEntity> saved = ArgumentCaptor.forClass(DriverPayoutAccountEntity.class);
        verify(accounts).save(saved.capture());
        assertThat(saved.getValue().getDriverId()).isEqualTo("d1");
        assertThat(saved.getValue().getTenantId()).isEqualTo("org-a");
        assertThat(saved.getValue().getAccountNumber()).isEqualTo("123456789012");
        assertThat(saved.getValue().getIfscCode()).isEqualTo("HDFC0001234");
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(response.getAccountNumberMasked()).isEqualTo("XXXXXXXX9012");
        assertThat(response.getAccountNumberLast4()).isEqualTo("9012");
        assertThat(response.getUpdatedAt()).isEqualTo(NOW);
        assertThat(response.toString()).doesNotContain("123456789012");
    }

    @Test
    void upsertReplacesTheExistingAccountKeepingItsCreationTime() {
        DriverPayoutAccountEntity existing = new DriverPayoutAccountEntity();
        existing.setDriverId("d1");
        existing.setAccountNumber("111111111");
        existing.setCreatedAt(NOW.minusDays(3));
        existing.setVersion(2L);
        when(drivers.findById("d1")).thenReturn(Optional.of(driver("d1", "org-a")));
        when(accounts.findByDriverId("d1")).thenReturn(Optional.of(existing));
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.upsert(STAFF, "d1", request("222222222"));

        assertThat(existing.getAccountNumber()).isEqualTo("222222222");
        assertThat(existing.getCreatedAt()).isEqualTo(NOW.minusDays(3));
        assertThat(existing.getUpdatedAt()).isEqualTo(NOW);
        assertThat(existing.getVersion()).isEqualTo(2L);
    }

    @Test
    void upsertStoresTheUpiIdAndReturnsItUnmaskedButNeverPrintsIt() {
        when(drivers.findById("d1")).thenReturn(Optional.of(driver("d1", "org-a")));
        when(accounts.findByDriverId("d1")).thenReturn(Optional.empty());
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PayoutAccountRequest request = request("123456789012");
        request.setUpiId(" Ravi@OkAxis ");

        PayoutAccountResponse response = service.upsert(DRIVER_1, "d1", request);

        ArgumentCaptor<DriverPayoutAccountEntity> saved = ArgumentCaptor.forClass(DriverPayoutAccountEntity.class);
        verify(accounts).save(saved.capture());
        assertThat(saved.getValue().getUpiId()).isEqualTo("ravi@okaxis");
        assertThat(response.getUpiId()).isEqualTo("ravi@okaxis");
        assertThat(request.toString()).doesNotContain("ravi@okaxis");
    }

    @Test
    void aRequestWithoutUpiIdKeepsTheStoredOne_andANullOneClearsIt() {
        DriverPayoutAccountEntity existing = new DriverPayoutAccountEntity();
        existing.setDriverId("d1");
        existing.setAccountNumber("111111111");
        existing.setUpiId("ravi@okaxis");
        when(drivers.findById("d1")).thenReturn(Optional.of(driver("d1", "org-a")));
        when(accounts.findByDriverId("d1")).thenReturn(Optional.of(existing));
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.upsert(DRIVER_1, "d1", request("222222222"));
        assertThat(existing.getUpiId()).isEqualTo("ravi@okaxis");

        PayoutAccountRequest clearing = request("222222222");
        clearing.setUpiId(null);
        service.upsert(DRIVER_1, "d1", clearing);
        assertThat(existing.getUpiId()).isNull();
    }

    @Test
    void anOmittedAccountNumberKeepsTheStoredOneButIsRequiredForANewAccount() {
        DriverPayoutAccountEntity existing = new DriverPayoutAccountEntity();
        existing.setDriverId("d1");
        existing.setAccountNumber("111111111");
        when(drivers.findById("d1")).thenReturn(Optional.of(driver("d1", "org-a")));
        when(accounts.findByDriverId("d1")).thenReturn(Optional.of(existing));
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.upsert(DRIVER_1, "d1", request(null));
        assertThat(existing.getAccountNumber()).isEqualTo("111111111");

        when(accounts.findByDriverId("d1")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.upsert(DRIVER_1, "d1", request(null)))
                .isInstanceOf(com.rider.dispatchservice.shared.exception.BookingException.class);
    }

    @Test
    void aDriverCannotSetAnotherDriversUpiId() {
        PayoutAccountRequest request = request("123456789");
        request.setUpiId("ravi@okaxis");
        assertThatThrownBy(() -> service.upsert(DRIVER_1, "d2", request)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(accounts, drivers);
    }

    @Test
    void getReturnsNullWhenNoAccountIsOnFile() {
        when(drivers.findById("d1")).thenReturn(Optional.of(driver("d1", "org-a")));
        when(accounts.findByDriverId("d1")).thenReturn(Optional.empty());

        assertThat(service.get(DRIVER_1, "d1")).isNull();
    }

    @Test
    void aDriverCannotReadOrWriteAnotherDriversAccount() {
        assertThatThrownBy(() -> service.get(DRIVER_1, "d2")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.upsert(DRIVER_1, "d2", request("123456789")))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(accounts, drivers);
    }

    @Test
    void staffMayReadAnyVisibleDriversAccount() {
        DriverPayoutAccountEntity stored = new DriverPayoutAccountEntity();
        stored.setAccountNumber("123456789");
        when(drivers.findById("d2")).thenReturn(Optional.of(driver("d2", "org-a")));
        when(accounts.findByDriverId("d2")).thenReturn(Optional.of(stored));

        assertThat(service.get(STAFF, "d2").getAccountNumberMasked()).isEqualTo("XXXXX6789");
    }

    @Test
    void anUnauthenticatedCallerIsRefused() {
        assertThatThrownBy(() -> service.get(null, "d1")).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        verifyNoInteractions(accounts, drivers);
    }

    @Test
    void aDriverThatIsMissingOrOfAnotherOrganizationIsNotFound() {
        when(drivers.findById("d1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(DRIVER_1, "d1")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.upsert(STAFF, "d1", request("123456789"))).isInstanceOf(NotFoundException.class);
        verify(accounts, never()).save(any());
    }

    @Test
    void registrationStoresTheAccountUnderTheNewDriversOrganization() {
        when(accounts.findByDriverId("d9")).thenReturn(Optional.empty());

        service.saveForNewDriver(driver("d9", "org-b"), request("987654321"));

        ArgumentCaptor<DriverPayoutAccountEntity> saved = ArgumentCaptor.forClass(DriverPayoutAccountEntity.class);
        verify(accounts).save(saved.capture());
        assertThat(saved.getValue().getDriverId()).isEqualTo("d9");
        assertThat(saved.getValue().getTenantId()).isEqualTo("org-b");
        assertThat(saved.getValue().getAccountHolderName()).isEqualTo("Ravi Kumar");
    }
}
