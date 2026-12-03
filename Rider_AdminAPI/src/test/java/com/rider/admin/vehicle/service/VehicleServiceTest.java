package com.rider.admin.vehicle.service;

import com.rider.admin.audit.service.AuditService;
import com.rider.admin.shared.enums.VehicleStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.vehicle.model.Vehicle;
import com.rider.admin.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Vehicle registration, verification lifecycle and document-expiry alerts. */
class VehicleServiceTest {

    private static final AuthContext ADMIN = new AuthContext("admin-1", "ADMIN");

    private VehicleRepository repo;
    private AuditService audit;
    private VehicleService service;

    @BeforeEach
    void setUp() {
        repo = mock(VehicleRepository.class);
        audit = mock(AuditService.class);
        service = new VehicleService(repo, audit);
        when(repo.save(any(Vehicle.class))).thenAnswer(i -> i.getArgument(0));
    }

    private Vehicle vehicle(String id, VehicleStatus status) {
        Vehicle v = new Vehicle();
        v.setId(id);
        v.setVehicleNumber("KA01-" + id);
        v.setStatus(status);
        when(repo.findByIdOrThrow(id)).thenReturn(v);
        return v;
    }

    @Test
    void registerForcesPendingVerificationAndAudits() {
        Vehicle v = new Vehicle();
        v.setVehicleNumber("KA01");
        v.setStatus(VehicleStatus.ACTIVE);
        when(repo.findByVehicleNumber("KA01")).thenReturn(Optional.empty());

        Vehicle saved = service.register(v, ADMIN);

        assertThat(saved.getStatus()).isEqualTo(VehicleStatus.PENDING_VERIFICATION);
        verify(audit).log(eq("admin-1"), eq("ADMIN"), eq("vehicle.register"), eq("Vehicle"), any(), any(), any(), eq(true), any(), any(), any());
    }

    @Test
    void registerRejectsADuplicateNumber() {
        Vehicle v = new Vehicle();
        v.setVehicleNumber("KA01");
        when(repo.findByVehicleNumber("KA01")).thenReturn(Optional.of(new Vehicle()));

        assertThatThrownBy(() -> service.register(v, ADMIN)).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT));
        verify(repo, never()).save(any());
    }

    @Test
    void verifyThenActivateWalksTheLifecycle() {
        Vehicle v = vehicle("1", VehicleStatus.PENDING_VERIFICATION);
        assertThatThrownBy(() -> service.activate("1", ADMIN)).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        service.verify("1", ADMIN);
        assertThat(v.getStatus()).isEqualTo(VehicleStatus.VERIFIED);
        assertThat(v.getVerifiedBy()).isEqualTo("admin-1");
        assertThat(v.getVerifiedAt()).isNotNull();

        assertThat(service.activate("1", ADMIN).getStatus()).isEqualTo(VehicleStatus.ACTIVE);
        assertThat(service.deactivate("1", ADMIN).getStatus()).isEqualTo(VehicleStatus.INACTIVE);
        verify(audit).log(eq("admin-1"), any(), eq("vehicle.deactivate"), any(), eq("1"), any(), any(), eq(true), any(), any(), any());
    }

    @Test
    void updateLocationStoresCoordinatesAndTimestamp() {
        Vehicle v = vehicle("1", VehicleStatus.ACTIVE);
        service.updateLocation("1", 12.5, 77.5);
        assertThat(v.getLatitude()).isEqualTo(12.5);
        assertThat(v.getLongitude()).isEqualTo(77.5);
        assertThat(v.getLocationUpdatedAt()).isNotNull();
    }

    @Test
    void findAllAndFindByIdDelegate() {
        Vehicle v = vehicle("1", VehicleStatus.ACTIVE);
        when(repo.findAll(eq("q"), eq(VehicleStatus.ACTIVE), eq("v"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(v)));
        assertThat(service.findAll("q", VehicleStatus.ACTIVE, "v", 0, 5).getContent()).containsExactly(v);
        assertThat(service.findById("1")).isSameAs(v);
    }

    @Test
    void maintenanceAlertsListOnlyDocumentsExpiringWithinTheWindow() {
        Instant now = Instant.now();
        Vehicle soon = new Vehicle();
        soon.setId("a");
        soon.setVehicleNumber(null);
        soon.setInsuranceExpiry(now.plus(5, ChronoUnit.DAYS));
        soon.setFitnessExpiry(now.plus(100, ChronoUnit.DAYS));
        Vehicle expired = new Vehicle();
        expired.setId("b");
        expired.setVehicleNumber("KA02");
        expired.setPermitExpiry(now.minus(2, ChronoUnit.DAYS));
        Vehicle later = new Vehicle();
        later.setId("c");
        later.setInsuranceExpiry(now.plus(100, ChronoUnit.DAYS));
        List<Vehicle> fleet = List.of(soon, expired, new Vehicle(), later);
        // the store answers the date-range query: any expiry on or before the threshold
        when(repo.findWithAnyExpiryOnOrBefore(any(Instant.class))).thenAnswer(inv -> {
            Instant threshold = inv.getArgument(0);
            return fleet.stream().filter(v -> java.util.stream.Stream.of(v.getInsuranceExpiry(), v.getFitnessExpiry(), v.getPermitExpiry())
                    .anyMatch(e -> e != null && !e.isAfter(threshold))).toList();
        });

        List<Map<String, Object>> alerts = service.getMaintenanceAlerts(30).get("alerts");

        assertThat(alerts).hasSize(2);
        assertThat(alerts.get(0)).containsEntry("alertType", "insurance").containsEntry("vehicleNumber", "");
        assertThat((Long) alerts.get(0).get("daysRemaining")).isBetween(3L, 5L);
        assertThat(alerts.get(1)).containsEntry("alertType", "permit").containsEntry("vehicleId", "b");
        assertThat((Long) alerts.get(1).get("daysRemaining")).isNegative();
        verify(repo, never()).findAll();
        org.mockito.ArgumentCaptor<Instant> threshold = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(repo).findWithAnyExpiryOnOrBefore(threshold.capture());
        assertThat(threshold.getValue()).isBetween(now.plus(30, ChronoUnit.DAYS), now.plus(31, ChronoUnit.DAYS));
    }
}
