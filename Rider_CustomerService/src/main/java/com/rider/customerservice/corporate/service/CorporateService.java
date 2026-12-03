package com.rider.customerservice.corporate.service;

import com.rider.customerservice.config.MoneyProperties;
import com.rider.customerservice.corporate.dto.CorporateAccountDetailsResponse;
import com.rider.customerservice.corporate.dto.CorporateAccountResponse;
import com.rider.customerservice.corporate.dto.CorporateEmployeeResponse;
import com.rider.customerservice.corporate.dto.CorporateEnrollmentResponse;
import com.rider.customerservice.corporate.dto.CreateCorporateRequest;
import com.rider.customerservice.corporate.dto.EnrollEmployeeRequest;
import com.rider.customerservice.corporate.entity.CorporateAccountEntity;
import com.rider.customerservice.corporate.entity.CorporateEmployeeEntity;
import com.rider.customerservice.corporate.repository.CorporateAccountRepository;
import com.rider.customerservice.corporate.repository.CorporateEmployeeRepository;
import com.rider.customerservice.security.TenantAccess;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.shared.money.AmountCurrency;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Ported from Rider_BookingsAPI's corporate/CorporateService.java. The monolith raised a
 * single {@code BookingException} for every failure (duplicate GSTIN, unknown account,
 * already-enrolled, no active enrollment), all mapped to one blanket 400 by its controller's
 * own exception handler. This service's exception taxonomy is finer-grained — "not found"
 * cases (unknown account, no active enrollment) are raised as {@link NotFoundException}
 * (404) rather than folded into the same 400 as validation failures.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CorporateService {

    private final CorporateAccountRepository accountRepository;
    private final CorporateEmployeeRepository employeeRepository;
    private final MoneyProperties moneyProperties;

    @Transactional
    public CorporateAccountResponse createAccount(CreateCorporateRequest req) {
        log.info("Creating corporate account for gstin={}", req.gstin());

        if (accountRepository.existsByGstinInOrganization(req.gstin(), TenantAccess.stamp())) {
            throw new CustomerServiceException("Corporate account already exists for GSTIN: " + req.gstin());
        }

        LocalDateTime now = LocalDateTime.now();
        // The account is kept in the currency of its credit limit, or the deployment currency (rider.currency) without one.
        String currency = req.creditLimit() != null ? req.creditLimit().code() : moneyProperties.getCurrency();
        BigDecimal creditLimit = req.creditLimit() != null
                ? req.creditLimit().value() : BigDecimal.ZERO;
        CorporateAccountEntity account = CorporateAccountEntity.builder()
                .id(UUID.randomUUID().toString())
                .tenantId(TenantAccess.stamp())
                .name(req.name())
                .gstin(req.gstin())
                .billingEmail(req.billingEmail())
                .contactPhone(req.contactPhone())
                .creditLimit(creditLimit)
                .creditLimitCurrency(AmountCurrency.of(creditLimit, currency))
                .usedCredit(BigDecimal.ZERO)
                .usedCreditCurrency(currency)
                .active(Boolean.TRUE)
                .createdAt(now)
                .updatedAt(now)
                .build();

        CorporateAccountEntity saved = accountRepository.save(account);
        log.info("Corporate account created with id={}", saved.getId());
        return CorporateAccountResponse.from(saved);
    }

    @Transactional
    public CorporateEmployeeResponse enrollEmployee(EnrollEmployeeRequest req) {
        log.info("Enrolling customerId={} under corporateAccountId={}", req.customerId(), req.corporateAccountId());

        employeeRepository.findByCustomerIdAndActive(req.customerId(), true).ifPresent(existing -> {
            throw new CustomerServiceException(
                    "Customer " + req.customerId() + " is already enrolled in a corporate account.");
        });

        accountRepository.findById(req.corporateAccountId()).orElseThrow(() ->
                new NotFoundException("Corporate account not found: " + req.corporateAccountId()));

        CorporateEmployeeEntity employee = CorporateEmployeeEntity.builder()
                .id(UUID.randomUUID().toString())
                .customerId(req.customerId())
                .tenantId(TenantAccess.stamp())
                .corporateAccountId(req.corporateAccountId())
                .costCenter(req.costCenter())
                .employeeCode(req.employeeCode())
                .active(Boolean.TRUE)
                .enrolledAt(LocalDateTime.now())
                .build();

        CorporateEmployeeEntity saved = employeeRepository.save(employee);
        log.info("Employee enrolled with id={}", saved.getId());
        return CorporateEmployeeResponse.from(saved);
    }

    public CorporateAccountDetailsResponse getAccountDetails(String accountId) {
        CorporateAccountEntity account = accountRepository.findById(accountId).orElseThrow(() ->
                new NotFoundException("Corporate account not found: " + accountId));

        List<CorporateEmployeeResponse> employees = employeeRepository.findByCorporateAccountId(accountId).stream()
                .map(CorporateEmployeeResponse::from)
                .toList();

        return new CorporateAccountDetailsResponse(CorporateAccountResponse.from(account), employees);
    }

    public CorporateEnrollmentResponse getCorporateForCustomer(String customerId) {
        CorporateEmployeeEntity employee = employeeRepository.findByCustomerIdAndActive(customerId, true)
                .orElseThrow(() -> new NotFoundException("No active corporate enrollment found for customer: " + customerId));

        CorporateAccountEntity account = accountRepository.findById(employee.getCorporateAccountId())
                .orElseThrow(() -> new NotFoundException("Corporate account not found: " + employee.getCorporateAccountId()));

        return new CorporateEnrollmentResponse(CorporateAccountResponse.from(account), CorporateEmployeeResponse.from(employee));
    }

    @Transactional
    public CorporateEmployeeResponse deactivateEmployee(String customerId) {
        CorporateEmployeeEntity employee = employeeRepository.findByCustomerIdAndActive(customerId, true)
                .orElseThrow(() -> new NotFoundException("No active corporate enrollment found for customer: " + customerId));

        employee.setActive(false);
        CorporateEmployeeEntity saved = employeeRepository.save(employee);
        log.info("Corporate enrollment deactivated for customerId={}", customerId);
        return CorporateEmployeeResponse.from(saved);
    }
}
