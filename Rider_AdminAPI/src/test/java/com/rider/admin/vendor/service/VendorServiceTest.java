package com.rider.admin.vendor.service;

import com.rider.admin.audit.service.AuditService;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.VendorStatus;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Vendor onboarding and approval rules. */
class VendorServiceTest {

    private static final AuthContext ADMIN = new AuthContext("admin-1", "ADMIN");

    private VendorRepository repo;
    private AuditService audit;
    private VendorService service;

    @BeforeEach
    void setUp() {
        repo = mock(VendorRepository.class);
        audit = mock(AuditService.class);
        service = new VendorService(repo, audit);
        when(repo.save(any(Vendor.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static Map<String, Object> application() {
        Map<String, Object> body = new HashMap<>();
        body.put("email", " Owner@Example.COM ");
        body.put("business_name", "Acme Cabs");
        body.put("owner_name", "Owner");
        body.put("phone", "9876543210");
        body.put("city", "Pune");
        body.put("gst_number", "GST1");
        body.put("pan_number", "PAN1");
        body.put("expected_fleet_size", "12");
        body.put("vehicle_types", List.of("AUTO", " ", "BIKE"));
        body.put("bank_details", Map.of("account_name", "Acme", "account_number", "123", "ifsc", "IFSC0001"));
        return body;
    }

    private Vendor vendor(String id, VendorStatus status) {
        Vendor v = new Vendor();
        v.setId(id);
        v.setStatus(status);
        when(repo.findByIdOrThrow(id)).thenReturn(v);
        return v;
    }

    private static void assertStatus(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(expected));
    }

    @Test
    void publicRegistrationStoresALowerCasedPendingApplicationWithBankDetails() {
        when(repo.findByEmail("owner@example.com")).thenReturn(Optional.empty());

        Map<String, Object> out = service.registerPublicVendor(application());

        assertThat(out).containsEntry("email", "owner@example.com").containsEntry("status", "pending_review")
                .containsEntry("expected_fleet_size", 12).containsEntry("vehicle_types", List.of("AUTO", "BIKE"));
        @SuppressWarnings("unchecked") Map<String, Object> bank = (Map<String, Object>) out.get("bank_details");
        assertThat(bank).containsEntry("account_name", "Acme").containsEntry("ifsc", "IFSC0001");
    }

    @Test
    void publicRegistrationAcceptsNumericFleetSizeAndMissingOptionalSections() {
        Map<String, Object> body = application();
        body.put("expected_fleet_size", 5);
        body.remove("bank_details");
        body.remove("vehicle_types");
        when(repo.findByEmail(any())).thenReturn(Optional.empty());

        Map<String, Object> out = service.registerPublicVendor(body);

        assertThat(out).containsEntry("expected_fleet_size", 5).containsEntry("vehicle_types", List.of());
    }

    @Test
    void duplicateEmailIsAConflictAndNothingIsSaved() {
        when(repo.findByEmail("owner@example.com")).thenReturn(Optional.of(new Vendor()));
        assertStatus(() -> service.registerPublicVendor(application()), HttpStatus.CONFLICT);
        verify(repo, never()).save(any());
    }

    @Test
    void missingFieldsAndBadFleetSizeAreBadRequests() {
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        for (String key : List.of("email", "business_name", "owner_name", "phone", "city", "gst_number", "pan_number")) {
            Map<String, Object> body = application();
            body.put(key, " ");
            assertStatus(() -> service.registerPublicVendor(body), HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> bad = application();
        bad.put("expected_fleet_size", "many");
        assertStatus(() -> service.registerPublicVendor(bad), HttpStatus.BAD_REQUEST);
    }

    @Test
    void approveMovesPendingToApprovedAndAudits() {
        Vendor v = vendor("v1", VendorStatus.PENDING_REVIEW);
        Vendor out = service.approve("v1", ADMIN);
        assertThat(out.getStatus()).isEqualTo(VendorStatus.APPROVED);
        assertThat(out.getApprovedBy()).isEqualTo("admin-1");
        assertThat(v.getApprovedAt()).isNotNull();
        verify(audit).log(eq("admin-1"), eq("ADMIN"), eq("vendor.approve"), eq("Vendor"), eq("v1"), any(), any(), eq(true), any(), any(), any());
    }

    @Test
    void approveRejectsAVendorThatIsNotPending() {
        vendor("v1", VendorStatus.APPROVED);
        assertStatus(() -> service.approve("v1", ADMIN), HttpStatus.BAD_REQUEST);
        verify(repo, never()).save(any());
    }

    @Test
    void rejectStoresTheReason() {
        vendor("v1", VendorStatus.PENDING_REVIEW);
        Vendor out = service.reject("v1", "bad docs", ADMIN);
        assertThat(out.getStatus()).isEqualTo(VendorStatus.REJECTED);
        assertThat(out.getRejectionReason()).isEqualTo("bad docs");
    }

    @Test
    void suspendOnlyApprovedVendors() {
        vendor("v1", VendorStatus.APPROVED);
        assertThat(service.suspend("v1", ADMIN).getStatus()).isEqualTo(VendorStatus.SUSPENDED);
        vendor("v2", VendorStatus.PENDING_REVIEW);
        assertStatus(() -> service.suspend("v2", ADMIN), HttpStatus.BAD_REQUEST);
    }

    @Test
    void listsMapVendorsToTheAdminShape() {
        Vendor v = new Vendor();
        v.setId("v1");
        v.setStatus(null);
        when(repo.findPendingApproval(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(v)));
        when(repo.findByStatus(eq(VendorStatus.APPROVED), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(repo.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(v, v)));
        vendor("v1", VendorStatus.APPROVED);

        PageResponse<Map<String, Object>> pending = service.findPendingApproval(0, 10);
        assertThat(pending.getContent()).hasSize(1);
        assertThat(pending.getContent().get(0)).containsEntry("vendor_id", "v1").containsEntry("status", null);
        assertThat(service.findAll(VendorStatus.APPROVED, 0, 10).getContent()).isEmpty();
        assertThat(service.findAll(null, 0, 10).getContent()).hasSize(2);
        assertThat(service.findById("v1")).containsEntry("status", "approved");
    }
}
