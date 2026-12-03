package com.rider.customerservice.admin.controller;

import com.rider.customerservice.admin.AdminCustomerConstants;
import com.rider.customerservice.admin.dto.AdminCustomerPage;
import com.rider.customerservice.admin.dto.AdminCustomerResponse;
import com.rider.customerservice.admin.dto.AdminCustomerStatsResponse;
import com.rider.customerservice.admin.dto.ReactivateCustomerRequest;
import com.rider.customerservice.admin.dto.SuspendCustomerRequest;
import com.rider.customerservice.admin.service.AdminCustomerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service admin API for Rider_AdminAPI. Secured by the X-Rider-Service-Token header
 * (see SecurityConfig's internal filter chain); end-user JWTs are not accepted here.
 */
@RestController
@RequestMapping(AdminCustomerConstants.INTERNAL_ADMIN_CUSTOMERS_PATH)
@RequiredArgsConstructor
public class InternalAdminCustomerController {

    private final AdminCustomerService adminCustomerService;

    @GetMapping
    public AdminCustomerPage list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminCustomerService.listCustomers(search, status, page, size);
    }

    @GetMapping("/stats")
    public AdminCustomerStatsResponse stats(@RequestParam(defaultValue = "6") int months) {
        return adminCustomerService.stats(months);
    }

    @GetMapping("/{customerId}")
    public AdminCustomerResponse get(@PathVariable String customerId) {
        return adminCustomerService.getCustomer(customerId);
    }

    @PostMapping("/{customerId}/suspend")
    public AdminCustomerResponse suspend(@PathVariable String customerId,
                                         @Valid @RequestBody(required = false) SuspendCustomerRequest request) {
        return adminCustomerService.suspend(customerId, request);
    }

    @PostMapping("/{customerId}/reactivate")
    public AdminCustomerResponse reactivate(@PathVariable String customerId,
                                            @Valid @RequestBody(required = false) ReactivateCustomerRequest request) {
        return adminCustomerService.reactivate(customerId, request);
    }
}
