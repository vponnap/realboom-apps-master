package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;
import com.rider.dispatchservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Organization A's payout account is invisible to organization B; unowned (legacy) rows stay visible. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(DriverPayoutAccountRepositoryImpl.class)
class TenantScopedDriverPayoutAccountRepositoryTest {

    @Autowired DriverPayoutAccountRepositoryImpl accounts;

    @BeforeEach
    void seed() {
        SecurityContextHolder.clearContext();
        accounts.save(account("a1", "org-a"));
        accounts.save(account("b1", "org-b"));
        accounts.save(account("legacy", null));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static DriverPayoutAccountEntity account(String driverId, String tenant) {
        DriverPayoutAccountEntity account = new DriverPayoutAccountEntity();
        account.setDriverId(driverId);
        account.setTenantId(tenant);
        account.setAccountHolderName("Holder " + driverId);
        account.setAccountNumber("123456789012");
        account.setIfscCode("HDFC0001234");
        account.setCreatedAt(LocalDateTime.of(2026, 11, 8, 10, 0));
        account.setUpdatedAt(LocalDateTime.of(2026, 11, 8, 10, 0));
        return account;
    }

    private static void as(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void organizationBCannotSeeOrganizationAsAccount() {
        as(new AuthPrincipal("admin-b", "ADMIN", "org-b"));

        assertThat(accounts.findByDriverId("a1")).isEmpty();
        assertThat(accounts.findByDriverId("b1")).isPresent();
        assertThat(accounts.findByDriverId("legacy")).isPresent();
    }

    @Test
    void organizationASeesOnlyItsOwnAndLegacyAccounts() {
        as(new AuthPrincipal("d", "DRIVER", "org-a"));

        assertThat(accounts.findByDriverId("a1")).get().extracting(DriverPayoutAccountEntity::getAccountHolderName)
                .isEqualTo("Holder a1");
        assertThat(accounts.findByDriverId("b1")).isEmpty();
    }

    @Test
    void aUserWithoutOrganizationSeesOnlyLegacyAndAServiceSeesAll() {
        as(new AuthPrincipal("u", "DRIVER"));
        assertThat(accounts.findByDriverId("a1")).isEmpty();
        assertThat(accounts.findByDriverId("legacy")).isPresent();

        as(new AuthPrincipal("internal-service", "SERVICE"));
        assertThat(accounts.findByDriverId("a1")).isPresent();
        assertThat(accounts.findByDriverId("b1")).isPresent();
    }

    @Test
    void anAccountIsVersionedAndUpdatedInPlace() {
        DriverPayoutAccountEntity stored = accounts.findByDriverId("a1").orElseThrow();
        Long before = stored.getVersion();
        stored.setBankName("HDFC Bank");
        accounts.save(stored);

        assertThat(before).isNotNull();
        assertThat(accounts.findByDriverId("a1")).get().extracting(DriverPayoutAccountEntity::getBankName)
                .isEqualTo("HDFC Bank");
    }
}
