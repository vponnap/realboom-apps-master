package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.dto.UpsertDriverRequest;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.security.AuthPrincipal;
import com.rider.dispatchservice.shared.exception.ConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A driver's phone number is unique per organization, not platform-wide. */
@SpringBootTest(properties = "rider.internal.service-token=test-service-token")
class DriverPhonePerOrganizationTest {

    @Autowired private DriverProfileService driverProfileService;
    @Autowired private DriverRepository driverRepository;
    @Autowired private InternalAdminDriverService internalAdminDriverService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockBean private DriverCacheService driverCacheService;

    @BeforeEach
    @AfterEach
    void clean() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("DELETE FROM driver_ride_request_events");
        jdbcTemplate.update("DELETE FROM driver_fcm_tokens");
        jdbcTemplate.update("DELETE FROM drivers");
    }

    private static void as(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("admin", "SERVICE", tenantId), null, List.of()));
    }

    private static UpsertDriverRequest request(String id, String phone) {
        UpsertDriverRequest request = new UpsertDriverRequest();
        request.setDriverId(id);
        request.setName("Driver " + id);
        request.setPhoneNumber(phone);
        return request;
    }

    private void seed(String id, String tenant, String phone, LocalDateTime createdAt) {
        driverRepository.save(DriverEntity.builder().id(id).name(id).phoneNumber(phone).tenantId(tenant)
                .status(DriverStatus.OFFLINE).isDriverOnline(false).createdAt(createdAt).build());
    }

    @Test
    void samePhoneInTwoOrganizationsBothSucceed() {
        as("org-a");
        driverProfileService.create(request("d-a", "9876543210"));
        as("org-b");
        driverProfileService.create(request("d-b", "9876543210"));

        as(null);
        assertThat(driverRepository.findById("d-a")).get().extracting(DriverEntity::getTenantId).isEqualTo("org-a");
        assertThat(driverRepository.findById("d-b")).get().extracting(DriverEntity::getTenantId).isEqualTo("org-b");
    }

    @Test
    void samePhoneTwiceInOneOrganizationConflictsOnCreateAndUpdate() {
        as("org-a");
        driverProfileService.create(request("d-1", "9876543210"));

        assertThatThrownBy(() -> driverProfileService.create(request("d-2", "9876543210")))
                .isInstanceOf(ConflictException.class);
        driverProfileService.create(request("d-3", "9000000000"));
        assertThatThrownBy(() -> driverProfileService.update("d-3", request("d-3", "9876543210")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void unownedDuplicatePhoneConflicts() {
        as(null);
        driverProfileService.create(request("d-1", "9876543210"));
        assertThatThrownBy(() -> driverProfileService.create(request("d-2", "9876543210")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void lookupReturnsOwnOrganizationsRowNotTheOtherOnes() {
        LocalDateTime t = LocalDateTime.of(2026, 1, 1, 0, 0);
        seed("d-a", "org-a", "9876543210", t.plusDays(1));
        seed("d-b", "org-b", "9876543210", t);

        as("org-a");
        assertThat(driverRepository.findByPhoneNumber("9876543210")).get().extracting(DriverEntity::getId).isEqualTo("d-a");
        assertThat(driverProfileService.findByPhone("+919876543210")).get().extracting(DriverEntity::getId).isEqualTo("d-a");
        assertThat(internalAdminDriverService.bulkLookup(List.of("9876543210"), null))
                .extracting(r -> r.getId()).containsExactly("d-a");
        as("org-c");
        assertThat(driverRepository.findByPhoneNumber("9876543210")).isEmpty();
    }

    @Test
    void ownRowBeatsUnownedRowAndUnrestrictedLookupPrefersUnownedElseOldestWithoutThrowing() {
        LocalDateTime t = LocalDateTime.of(2026, 1, 1, 0, 0);
        seed("d-a", "org-a", "9876543210", t.plusDays(2));
        seed("d-b", "org-b", "9876543210", t);
        seed("d-n", null, "9876543210", t.plusDays(1));

        as("org-a");
        assertThat(driverRepository.findByPhoneNumber("9876543210")).get().extracting(DriverEntity::getId).isEqualTo("d-a");
        as("org-b");
        assertThat(driverRepository.findByPhoneNumber("9876543210")).get().extracting(DriverEntity::getId).isEqualTo("d-b");
        as(null);
        assertThat(driverRepository.findByPhoneNumber("9876543210")).get().extracting(DriverEntity::getId).isEqualTo("d-n");
        assertThat(driverRepository.findByPhoneNumberIn(List.of("9876543210"))).extracting(DriverEntity::getId).containsExactly("d-n");

        jdbcTemplate.update("DELETE FROM drivers WHERE id = 'd-n'");
        assertThat(driverRepository.findByPhoneNumber("9876543210")).get().extracting(DriverEntity::getId).isEqualTo("d-b");
    }
}
