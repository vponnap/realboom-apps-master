package com.rider.customerservice.admin.controller;

import com.rider.customerservice.admin.AdminCustomerConstants;
import com.rider.customerservice.admin.dto.AdminCustomerPage;
import com.rider.customerservice.admin.dto.AdminCustomerResponse;
import com.rider.customerservice.admin.dto.AdminCustomerStatsResponse;
import com.rider.customerservice.admin.dto.BlockCustomerRequest;
import com.rider.customerservice.admin.dto.UnblockCustomerRequest;
import com.rider.customerservice.admin.service.AdminCustomerModerationService;
import com.rider.customerservice.admin.service.AdminCustomerService;
import com.rider.customerservice.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


/**
 * Browser-reachable customer administration for Rider_AdminWeb (through Rider_ApiGateway, which checks the
 * caller's privilege per path). The acting admin is always taken from the bearer token, never from the body.
 * As defence in depth, tokens of end-user roles (customer, driver) are refused even if one reaches the service.
 * Service-to-service callers (Rider_AdminAPI) keep using {@code /api/v1/internal/admin/customers}.
 */
@RestController
@RequestMapping(AdminCustomerConstants.ADMIN_CUSTOMERS_PATH)
@RequiredArgsConstructor
@Tag(name = "Customer administration", description = "Staff view and block/unblock of customer accounts.")
public class AdminCustomerController {

    private final AdminCustomerService adminCustomerService;
    private final AdminCustomerModerationService moderationService;

    @Operation(summary = "Search customers",
            description = "Case-insensitive contains match on name, phone and email; optional status filter "
                    + "(ACTIVE, SUSPENDED, BANNED). Newest first, id as tie-break. Page size is capped at 100.")
    @GetMapping
    public AdminCustomerPage list(
            @RequestParam(required = false) @Parameter(description = "Text to find in name, phone or email") String search,
            @RequestParam(required = false) @Parameter(description = "ACTIVE, SUSPENDED, BANNED or ALL") String status,
            @RequestParam(defaultValue = "0") @Parameter(description = "Zero-based page index") int page,
            @RequestParam(defaultValue = "" + AdminCustomerConstants.DEFAULT_PAGE_SIZE) @Parameter(description = "Page size, max 100") int size,
            @AuthenticationPrincipal AuthPrincipal principal) {
        requireStaff(principal);
        return adminCustomerService.listCustomers(search, status, page, size);
    }

    @Operation(summary = "Customer statistics",
            description = "Total customers, how many are active, suspended and banned, and sign-ups per month "
                    + "for the last few months (default 6; the service caps the maximum).")
    @GetMapping(AdminCustomerConstants.STATS_SUBPATH)
    public AdminCustomerStatsResponse stats(
            @RequestParam(defaultValue = "" + AdminCustomerConstants.DEFAULT_STATS_MONTHS) @Parameter(description = "Months of sign-up history") int months,
            @AuthenticationPrincipal AuthPrincipal principal) {
        requireStaff(principal);
        return adminCustomerService.stats(months);
    }

    @Operation(summary = "Get one customer")
    @GetMapping("/{customerId}")
    public AdminCustomerResponse get(@PathVariable String customerId, @AuthenticationPrincipal AuthPrincipal principal) {
        requireStaff(principal);
        return adminCustomerService.getCustomer(customerId);
    }

    @Operation(summary = "Block a customer",
            description = "Suspends the account. A reason is required; an optional end time makes the block temporary. "
                    + "Recorded in the audit trail with the before and after state.")
    @PostMapping(AdminCustomerConstants.BLOCK_SUBPATH)
    public AdminCustomerResponse block(@PathVariable String customerId,
                                       @Valid @RequestBody BlockCustomerRequest request,
                                       @AuthenticationPrincipal AuthPrincipal principal) {
        requireStaff(principal);
        return moderationService.block(customerId, request, principal);
    }

    @Operation(summary = "Unblock a customer",
            description = "Reactivates the account and clears the block details. A reason is required.")
    @PostMapping(AdminCustomerConstants.UNBLOCK_SUBPATH)
    public AdminCustomerResponse unblock(@PathVariable String customerId,
                                         @Valid @RequestBody UnblockCustomerRequest request,
                                         @AuthenticationPrincipal AuthPrincipal principal) {
        requireStaff(principal);
        return moderationService.unblock(customerId, request, principal);
    }

    private static void requireStaff(AuthPrincipal principal) {
        if (principal == null || principal.isCustomer() || principal.isDriver()) {
            throw new AccessDeniedException(AdminCustomerConstants.FORBIDDEN_ROLE_MESSAGE);
        }
    }
}
