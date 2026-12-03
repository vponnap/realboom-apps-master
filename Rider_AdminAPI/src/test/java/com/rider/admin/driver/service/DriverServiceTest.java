package com.rider.admin.driver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.driver.model.Driver;
import com.rider.admin.driver.repository.DriverRepository;
import com.rider.admin.integration.dispatch.DispatchServiceClient;
import com.rider.admin.integration.dms.DmsClient;
import com.rider.admin.integration.uam.UamClient;
import com.rider.admin.integration.uam.UamUserSummary;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.DriverStatus;
import com.rider.admin.shared.enums.VehicleType;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.vendor.model.Vendor;
import com.rider.admin.vendor.repository.VendorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Driver lifecycle rules: who may be approved, rejected, suspended, and how the Dispatch list falls back. */
class DriverServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AuthContext ADMIN = new AuthContext("admin-1", "ADMIN");

    private DriverRepository drivers;
    private AuditService audit;
    private VendorRepository vendors;
    private UamClient uam;
    private DmsClient dms;
    private DispatchServiceClient dispatch;
    private DriverBgvResolver bgv;
    private DriverService service;

    @BeforeEach
    void setUp() {
        drivers = mock(DriverRepository.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        audit = mock(AuditService.class);
        vendors = mock(VendorRepository.class);
        uam = mock(UamClient.class);
        dms = mock(DmsClient.class);
        dispatch = mock(DispatchServiceClient.class);
        bgv = mock(DriverBgvResolver.class);
        service = new DriverService(drivers, audit, vendors, uam, dms, dispatch, bgv);
    }

    private static JsonNode json(String text) {
        try {
            return JSON.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Driver driver(String id, DriverStatus status) {
        Driver d = new Driver();
        d.setId(id);
        d.setPhoneNumber("+919876543210");
        d.setFullName("Asha");
        d.setStatus(status);
        org.mockito.Mockito.doReturn(d).when(drivers).findByIdOrThrow(id);
        org.mockito.Mockito.doReturn(d).when(drivers).save(any(Driver.class));
        return d;
    }

    private void assertBadRequest(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void approveActivatesAnApprovableDriverSyncsDispatchAndAudits() {
        Driver d = driver("d1", DriverStatus.DOCS_VERIFIED);
        when(uam.findByPhone(any())).thenReturn(Optional.of(new UamUserSummary("u", "n", null, null, List.of("DRIVER"), "ACTIVE", true)));

        Driver result = service.approve("d1", ADMIN);

        assertThat(result.getStatus()).isEqualTo(DriverStatus.ACTIVE);
        verify(dispatch).upsertByPhone(eq(d.getPhoneNumber()), eq("Asha"), any(), any(), any(), eq(true));
        verify(audit).log(eq("admin-1"), eq("ADMIN"), eq("driver.approve"), eq("Driver"), eq("d1"),
                isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
    }

    @Test
    void approveStillWorksWhenUamLookupFailsOrFindsNothing() {
        driver("d1", DriverStatus.UNDER_REVIEW);
        when(uam.findByPhone(any())).thenReturn(Optional.empty());
        assertThat(service.approve("d1", ADMIN).getStatus()).isEqualTo(DriverStatus.ACTIVE);

        driver("d2", DriverStatus.BGV_IN_PROGRESS);
        when(uam.findByPhone(any())).thenThrow(new IllegalStateException("uam down"));
        assertThat(service.approve("d2", ADMIN).getStatus()).isEqualTo(DriverStatus.ACTIVE);
    }

    @Test
    void approveRejectsADriverInTheWrongState() {
        driver("d1", DriverStatus.REGISTERED);
        assertBadRequest(() -> service.approve("d1", ADMIN));
        verify(drivers, never()).save(any());
        verify(dispatch, never()).upsertByPhone(any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectStoresReasonButNeverRejectsAnActiveDriver() {
        driver("d1", DriverStatus.UNDER_REVIEW);
        Driver rejected = service.reject("d1", "blurry", ADMIN);
        assertThat(rejected.getStatus()).isEqualTo(DriverStatus.REJECTED);
        assertThat(rejected.getRejectionReason()).isEqualTo("blurry");

        driver("d2", DriverStatus.ACTIVE);
        assertBadRequest(() -> service.reject("d2", "x", ADMIN));
    }

    @Test
    void suspendOnlyActiveDriversAndDeactivatesInDispatch() {
        Driver d = driver("d1", DriverStatus.ACTIVE);
        d.setPreferredVehicleType(VehicleType.values()[0]);
        Driver suspended = service.suspend("d1", "fraud", ADMIN);
        assertThat(suspended.getStatus()).isEqualTo(DriverStatus.SUSPENDED);
        assertThat(suspended.getSuspendedBy()).isEqualTo("admin-1");
        assertThat(suspended.getSuspendedAt()).isNotNull();
        verify(dispatch).upsertByPhone(any(), any(), any(), eq(VehicleType.values()[0].name()), any(), eq(false));

        driver("d2", DriverStatus.REGISTERED);
        assertBadRequest(() -> service.suspend("d2", "x", ADMIN));
    }

    @Test
    void reactivateOnlySuspendedDrivers() {
        Driver d = driver("d1", DriverStatus.SUSPENDED);
        d.setSuspensionReason("fraud");
        Driver r = service.reactivate("d1", ADMIN);
        assertThat(r.getStatus()).isEqualTo(DriverStatus.ACTIVE);
        assertThat(r.getSuspensionReason()).isNull();

        driver("d2", DriverStatus.ACTIVE);
        assertBadRequest(() -> service.reactivate("d2", ADMIN));
    }

    @Test
    void clearBgvActivatesAndRecordsWho() {
        driver("d1", DriverStatus.BGV_IN_PROGRESS);
        Driver r = service.clearBgv("d1", ADMIN);
        assertThat(r.isBgvCleared()).isTrue();
        assertThat(r.getBgvClearedBy()).isEqualTo("admin-1");
        assertThat(r.getStatus()).isEqualTo(DriverStatus.ACTIVE);
        verify(dispatch).upsertByPhone(any(), any(), any(), isNull(), any(), eq(true));
    }

    @Test
    void sendOtpNormalisesPhoneAndRejectsGarbage() {
        assertThat(service.sendOnboardingOtp("+919876543210")).containsEntry("phone", "+919876543210").containsEntry("otp_sent", true);
        assertBadRequest(() -> service.sendOnboardingOtp("abc"));
    }

    @Test
    void verifyOtpValidatesFormatAndCreatesOrReusesDriver() {
        assertBadRequest(() -> service.verifyOnboardingOtp("+919876543210", "12"));
        assertBadRequest(() -> service.verifyOnboardingOtp("+919876543210", null));
        assertBadRequest(() -> service.verifyOnboardingOtp("+919876543210", " "));

        Driver created = new Driver();
        created.setId("new");
        when(drivers.findByPhoneNumber(any())).thenReturn(Optional.empty());
        org.mockito.Mockito.doReturn(created).when(drivers).save(any(Driver.class));
        Map<String, Object> out = service.verifyOnboardingOtp("+919876543210", "1234");
        assertThat(out).containsEntry("driver_id", "new").containsEntry("status", "registered");

        Driver existing = new Driver();
        existing.setId("old");
        existing.setStatus(DriverStatus.ACTIVE);
        when(drivers.findByPhoneNumber(any())).thenReturn(Optional.of(existing));
        assertThat(service.verifyOnboardingOtp("+919876543210", "1234")).containsEntry("driver_id", "old")
                .containsEntry("onboarding_token", "old");
    }

    @Test
    void registerOnboardingDriverFillsProfileAndCreatesDispatchProfile() {
        Driver d = driver("d1", DriverStatus.REGISTERED);
        Vendor v = new Vendor();
        v.setId("v1");
        v.setBusinessName("Acme");
        when(vendors.findById("v1")).thenReturn(Optional.of(v));
        Map<String, Object> body = new HashMap<>();
        body.put("driver_id", "d1");
        body.put("name", " Asha K ");
        body.put("email", "a@b.c");
        body.put("vendor_id", "v1");
        body.put("vehicle_type", VehicleType.values()[0].name().toLowerCase().replace('_', '-'));
        body.put("vehicle_number", "KA01AB1234");

        Map<String, Object> out = service.registerOnboardingDriver(body);

        assertThat(d.isVendorDriver()).isTrue();
        assertThat(d.getCurrentVehicleId()).isEqualTo("KA01AB1234");
        assertThat(out).containsEntry("registered", true).containsEntry("vendor_name", "Acme").containsEntry("name", "Asha K");
        verify(dispatch).upsertByPhone(eq(d.getPhoneNumber()), eq("Asha K"), eq("a@b.c"), any(), eq("KA01AB1234"), isNull());
    }

    @Test
    void registerOnboardingDriverByPhoneAndValidationFailures() {
        Driver d = new Driver();
        d.setId("d9");
        when(drivers.findByPhoneNumber(any())).thenReturn(Optional.of(d));
        Map<String, Object> body = new HashMap<>();
        body.put("phone", "+919876543210");
        body.put("name", "N");
        body.put("email", "e@e.e");
        assertThat(service.registerOnboardingDriver(body)).containsEntry("driver_id", "d9");

        body.put("vehicle_type", "spaceship");
        assertBadRequest(() -> service.registerOnboardingDriver(body));
        body.remove("vehicle_type");
        body.put("email", " ");
        assertBadRequest(() -> service.registerOnboardingDriver(body));

        when(drivers.findByPhoneNumber(any())).thenReturn(Optional.empty());
        Map<String, Object> unknown = new HashMap<>(Map.of("phone", "+919876543211"));
        assertThatThrownBy(() -> service.registerOnboardingDriver(unknown)).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void onboardingStatusReadsTheDriver() {
        Driver d = driver("d1", DriverStatus.REGISTERED);
        d.setFullName(" ");
        assertThat(service.getOnboardingStatus("d1")).containsEntry("registered", false).containsEntry("driver_id", "d1");
    }

    @Test
    void findPendingMapsRegistryRows() {
        Driver d = driver("d1", DriverStatus.UNDER_REVIEW);
        d.setVendorId("gone");
        when(vendors.findById("gone")).thenReturn(Optional.empty());
        when(drivers.findPendingDrivers(eq("v"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(d)));

        PageResponse<Map<String, Object>> page = service.findPending("v", 0, 10);

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0)).containsEntry("status", "under_review").containsEntry("vendor_name", "gone");
    }

    @Test
    void findAllWithoutFiltersUsesDispatchAndMarksUnknownDriversActiveOrSuspended() {
        when(dispatch.driversPage("q", 0, 10)).thenReturn(json(
                "{\"totalElements\":11,\"content\":[{\"id\":\"x\",\"phoneNumber\":\"+911\",\"name\":\"N\",\"isDriverOnline\":true},"
                        + "{\"id\":\"y\",\"status\":\"SUSPENDED\"}]}"));
        when(drivers.findByPhoneNumber(any())).thenReturn(Optional.empty());

        PageResponse<Map<String, Object>> page = service.findAll("q", null, " ", 0, 10);

        assertThat(page.getTotalElements()).isEqualTo(11);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent().get(0)).containsEntry("status", "active").containsEntry("online", true);
        assertThat(page.getContent().get(1)).containsEntry("status", "suspended");
        verify(bgv).apply(page.getContent());
    }

    @Test
    void everyListAndDetailAsksWhetherOnboardingCompletedTheBgvButNotThePendingQueue() {
        when(drivers.findAll(any(), eq(DriverStatus.ACTIVE), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        PageResponse<Map<String, Object>> filtered = service.findAll(null, DriverStatus.ACTIVE, null, 0, 5);
        verify(bgv).apply(filtered.getContent());

        when(drivers.findById("dx")).thenReturn(Optional.empty());
        when(dispatch.driversByIds(any())).thenReturn(Map.of("dx", json("{\"id\":\"dx\"}")));
        service.findById("dx", "a");
        verify(bgv).apply(org.mockito.ArgumentMatchers.argThat(rows -> rows.size() == 1
                && "dx".equals(rows.iterator().next().get("dispatch_driver_id"))));

        when(drivers.findPendingDrivers(any(), any())).thenReturn(new PageImpl<>(List.of()));
        org.mockito.Mockito.clearInvocations(bgv);
        service.findPending(null, 0, 5);
        verify(bgv, never()).apply(any());
    }

    @Test
    void findAllUsesAdminApprovalStateWhenPhoneIsKnownAndFallsBackWhenDispatchFails() {
        Driver known = new Driver();
        known.setId("k");
        known.setStatus(DriverStatus.ACTIVE);
        when(drivers.findByPhoneNumber(any())).thenReturn(Optional.of(known));
        when(dispatch.driversPage(any(), anyInt(), anyInt())).thenReturn(json(
                "{\"content\":[{\"id\":\"dd\",\"phoneNumber\":\"+919876543210\"}]}"));
        PageResponse<Map<String, Object>> merged = service.findAll(null, null, null, 0, 5);
        assertThat(merged.getContent().get(0)).containsEntry("id", "k").containsEntry("dispatch_driver_id", "dd");

        when(dispatch.driversPage(any(), anyInt(), anyInt())).thenThrow(new IllegalStateException("down"));
        when(drivers.findAll(any(), any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(known)));
        assertThat(service.findAll(null, null, null, 0, 5).getContent()).hasSize(1);

        doReturn(null).when(dispatch).driversPage(any(), anyInt(), anyInt());
        PageResponse<Map<String, Object>> empty = service.findAll(null, null, null, 0, 1);
        assertThat(empty.getContent()).isEmpty();
        assertThat(empty.getTotalPages()).isZero();
    }

    @Test
    void findAllWithStatusFilterSkipsDispatch() {
        when(drivers.findAll(any(), eq(DriverStatus.ACTIVE), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        service.findAll(null, DriverStatus.ACTIVE, null, 0, 5);
        verify(dispatch, never()).driversPage(any(), anyInt(), anyInt());
    }

    @Test
    void findByIdIncludesDmsDocumentsAndDegradesWhenDmsIsDown() {
        driver("d1", DriverStatus.ACTIVE);
        var existing = drivers.findByIdOrThrow("d1");
        when(drivers.findById("d1")).thenReturn(Optional.of(existing));
        when(dms.listForDriver("d1", "admin-1")).thenReturn(List.of());
        assertThat(service.findById("d1", "admin-1").get("dms_documents")).isEqualTo(List.of());

        when(dms.listForDriver("d1", "admin-1")).thenThrow(new IllegalStateException("dms down"));
        assertThat(service.findById("d1", "admin-1").get("dms_documents")).isEqualTo(List.of());
    }

    @Test
    void findByIdFallsBackToDispatchOnlyDriversOrNotFound() {
        when(drivers.findById("dx")).thenReturn(Optional.empty());
        when(dispatch.driversByIds(any())).thenReturn(Map.of("dx", json("{\"id\":\"dx\"}")));
        assertThat(service.findById("dx", "a")).containsEntry("dispatch_driver_id", "dx").containsKey("dms_documents");

        when(dispatch.driversByIds(any())).thenReturn(Map.of());
        assertThatThrownBy(() -> service.findById("dx", "a")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(dispatch, never()).upsertByPhone(any(), any(), any(), any(), any(), anyBoolean());
    }
}
