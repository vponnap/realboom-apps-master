package com.rider.dispatchservice.driver.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rider.dispatchservice.driver.controller.InternalDriverUpiController;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;
import com.rider.dispatchservice.driver.repository.DriverPayoutAccountRepository;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.security.AuthPrincipal;
import com.rider.dispatchservice.shared.exception.BookingException;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The internal UPI id read: only within the organization named, null when the driver has none. */
class DriverUpiIdLookupTest {

    private final DriverPayoutAccountRepository accounts = mock(DriverPayoutAccountRepository.class);
    private final DriverRepository drivers = mock(DriverRepository.class);
    private final DriverPayoutAccountService service = new DriverPayoutAccountService(accounts, drivers, Clock.systemUTC());
    private final InternalDriverUpiController controller = new InternalDriverUpiController(service);

    private void driver(String tenant, String upiId) {
        when(drivers.findById("d1")).thenReturn(Optional.of(DriverEntity.builder().id("d1").name("Ravi").tenantId(tenant).build()));
        DriverPayoutAccountEntity account = new DriverPayoutAccountEntity();
        account.setDriverId("d1");
        account.setUpiId(upiId);
        when(accounts.findByDriverId("d1")).thenReturn(Optional.of(account));
    }

    @Test
    void theServiceActingInTheDriversOrganizationReadsTheUpiId() {
        driver("org-a", "ravi@okbank");

        assertThat(controller.upiId("d1", new AuthPrincipal("internal-service", "SERVICE", "org-a")).upiId())
                .isEqualTo("ravi@okbank");
    }

    @Test
    void noUpiIdOrNoAccountIsNull() {
        driver("org-a", null);
        assertThat(service.upiIdInOrganization("d1", "org-a")).isNull();
        when(accounts.findByDriverId("d1")).thenReturn(Optional.empty());
        assertThat(service.upiIdInOrganization("d1", "org-a")).isNull();
    }

    @Test
    void anotherOrganizationsDriverIsNotFound() {
        driver("org-b", "ravi@okbank");

        assertThatThrownBy(() -> service.upiIdInOrganization("d1", "org-a")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void withoutAnOrganizationNothingIsRead() {
        assertThatThrownBy(() -> controller.upiId("d1", new AuthPrincipal("internal-service", "SERVICE", null)))
                .isInstanceOf(BookingException.class);
        assertThatThrownBy(() -> controller.upiId("d1", null)).isInstanceOf(BookingException.class);
        assertThatThrownBy(() -> service.upiIdInOrganization("d1", " ")).isInstanceOf(BookingException.class);
        verifyNoInteractions(drivers, accounts);
    }

    @Test
    void anUnknownDriverIsNotFound() {
        when(drivers.findById("d9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.upiIdInOrganization("d9", "org-a")).isInstanceOf(NotFoundException.class);
    }
}
