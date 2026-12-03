package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.DriverProperties;
import com.rider.dispatchservice.driver.dto.DriverResponse;
import com.rider.dispatchservice.driver.dto.PayoutAccountRequest;
import com.rider.dispatchservice.driver.dto.UpsertDriverRequest;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.shared.exception.BookingException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Date of birth and the registration-time payout account on the driver profile create/update. */
class DriverProfileServiceDobAndPayoutTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC);

    private final DriverRepository drivers = mock(DriverRepository.class);
    private final DriverCacheService cache = mock(DriverCacheService.class);
    private final DriverOnlineTimeService onlineTime = mock(DriverOnlineTimeService.class);
    private final DriverPayoutAccountService payoutAccounts = mock(DriverPayoutAccountService.class);
    private final DriverProfileService service = new DriverProfileService(drivers, cache, onlineTime,
            new DriverAgePolicy(CLOCK, new DriverProperties(18)), payoutAccounts);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static UpsertDriverRequest request(LocalDate dob) {
        UpsertDriverRequest request = new UpsertDriverRequest();
        request.setDriverId("d1");
        request.setName("Ravi Kumar");
        request.setPhoneNumber("+919876543210");
        request.setDateOfBirth(dob);
        return request;
    }

    private static PayoutAccountRequest account() {
        PayoutAccountRequest account = new PayoutAccountRequest();
        account.setAccountHolderName("Ravi Kumar");
        account.setAccountNumber("123456789012");
        account.setIfscCode("HDFC0001234");
        return account;
    }

    @Test
    void createStoresTheDateOfBirthAndThePayoutAccount() {
        when(drivers.existsById("d1")).thenReturn(false);
        UpsertDriverRequest request = request(LocalDate.of(2008, 11, 8));
        PayoutAccountRequest account = account();
        request.setPayoutAccount(account);

        DriverResponse response = service.create(request);

        assertThat(response.getDateOfBirth()).isEqualTo(LocalDate.of(2008, 11, 8));
        verify(drivers).save(any(DriverEntity.class));
        verify(payoutAccounts).saveForNewDriver(org.mockito.ArgumentMatchers.argThat(d -> "d1".equals(d.getId())
                && LocalDate.of(2008, 11, 8).equals(d.getDateOfBirth())), eq(account));
    }

    @Test
    void createWithoutPayoutAccountStoresNoAccount() {
        service.create(request(null));
        verifyNoInteractions(payoutAccounts);
    }

    @Test
    void createWithAnUnderAgeDateOfBirthIsRefusedBeforeAnythingIsSaved() {
        UpsertDriverRequest request = request(LocalDate.of(2008, 11, 9));
        request.setPayoutAccount(account());

        assertThatThrownBy(() -> service.create(request)).isInstanceOf(BookingException.class)
                .hasMessage("Driver must be at least 18 years old.");
        verify(drivers, never()).save(any());
        verifyNoInteractions(payoutAccounts);
    }

    @Test
    void updateWithoutDateOfBirthKeepsTheStoredOneAndIgnoresAPayoutAccount() {
        DriverEntity stored = DriverEntity.builder().id("d1").name("Old").phoneNumber("+919876543210")
                .dateOfBirth(LocalDate.of(1990, 5, 1)).build();
        when(drivers.findById("d1")).thenReturn(Optional.of(stored));
        UpsertDriverRequest request = request(null);
        request.setPayoutAccount(account());

        DriverResponse response = service.update("d1", request);

        assertThat(response.getDateOfBirth()).isEqualTo(LocalDate.of(1990, 5, 1));
        assertThat(stored.getName()).isEqualTo("Ravi Kumar");
        verifyNoInteractions(payoutAccounts);
    }

    @Test
    void updateWithADateOfBirthChecksAndStoresIt() {
        DriverEntity stored = DriverEntity.builder().id("d1").phoneNumber("+919876543210").build();
        when(drivers.findById("d1")).thenReturn(Optional.of(stored));

        service.update("d1", request(LocalDate.of(1995, 2, 3)));
        assertThat(stored.getDateOfBirth()).isEqualTo(LocalDate.of(1995, 2, 3));

        assertThatThrownBy(() -> service.update("d1", request(LocalDate.of(2030, 1, 1))))
                .isInstanceOf(BookingException.class);
        assertThat(stored.getDateOfBirth()).isEqualTo(LocalDate.of(1995, 2, 3));
        verify(drivers, never()).existsByPhoneNumberInOrganization(anyString(), any());
    }
}
