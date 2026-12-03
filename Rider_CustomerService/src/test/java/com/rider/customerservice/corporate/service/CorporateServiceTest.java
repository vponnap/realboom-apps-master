package com.rider.customerservice.corporate.service;


import com.rider.customerservice.shared.money.Money;
import com.rider.customerservice.config.MoneyProperties;
import com.rider.customerservice.corporate.dto.CreateCorporateRequest;
import com.rider.customerservice.corporate.dto.EnrollEmployeeRequest;
import com.rider.customerservice.corporate.entity.CorporateAccountEntity;
import com.rider.customerservice.corporate.entity.CorporateEmployeeEntity;
import com.rider.customerservice.corporate.repository.CorporateAccountRepository;
import com.rider.customerservice.corporate.repository.CorporateEmployeeRepository;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CorporateServiceTest {

    private final CorporateAccountRepository accountRepository = mock(CorporateAccountRepository.class);
    private final CorporateEmployeeRepository employeeRepository = mock(CorporateEmployeeRepository.class);
    private final MoneyProperties moneyProperties = new MoneyProperties();
    private final CorporateService corporateService = new CorporateService(accountRepository, employeeRepository, moneyProperties);

    private static Money inr(String value) {
        return Money.of(new BigDecimal(value), "INR");
    }

    @Test
    void createAccountRejectsDuplicateGstin() {
        when(accountRepository.existsByGstinInOrganization("GST123", null)).thenReturn(true);

        CreateCorporateRequest req = new CreateCorporateRequest("Acme", "GST123", "b@acme.com", "999", inr("5000"));

        assertThatThrownBy(() -> corporateService.createAccount(req))
                .isInstanceOf(CustomerServiceException.class);
    }

    @Test
    void createAccountDefaultsCreditLimitAndActive() {
        when(accountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = corporateService.createAccount(
                new CreateCorporateRequest("Acme", "GST999", "b@acme.com", "999", null));

        assertThat(response.creditLimit()).isEqualTo(inr("0"));
        assertThat(response.usedCredit()).isEqualTo(inr("0"));
        assertThat(response.active()).isTrue();
    }

    @Test
    void createAccountKeepsTheCreditLimitAndItsCurrency() {
        when(accountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = corporateService.createAccount(
                new CreateCorporateRequest("Acme", "GST999", "b@acme.com", "999", Money.of(new BigDecimal("1234.5"), "AED")));

        assertThat(response.creditLimit()).isEqualTo(new Money("AED", new BigDecimal("1234.50")));
        assertThat(response.usedCredit()).isEqualTo(new Money("AED", new BigDecimal("0.00")));
    }

    @Test
    void createAccountRecordsEachAmountInTheDefaultCurrency() {
        when(accountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        corporateService.createAccount(new CreateCorporateRequest("Acme", "GST999", "b@acme.com", "999", inr("500")));

        ArgumentCaptor<CorporateAccountEntity> saved = ArgumentCaptor.forClass(CorporateAccountEntity.class);
        verify(accountRepository).save(saved.capture());
        assertThat(saved.getValue().getCreditLimitCurrency()).isEqualTo("INR");
        assertThat(saved.getValue().getUsedCreditCurrency()).isEqualTo("INR");
    }

    @Test
    void createAccountRecordsTheConfiguredCurrency() {
        moneyProperties.setCurrency("AED");
        when(accountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        corporateService.createAccount(new CreateCorporateRequest("Acme", "GST999", "b@acme.com", "999", null));

        ArgumentCaptor<CorporateAccountEntity> saved = ArgumentCaptor.forClass(CorporateAccountEntity.class);
        verify(accountRepository).save(saved.capture());
        assertThat(saved.getValue().getCreditLimit()).isEqualByComparingTo("0");
        assertThat(saved.getValue().getCreditLimitCurrency()).isEqualTo("AED");
        assertThat(saved.getValue().getUsedCreditCurrency()).isEqualTo("AED");
    }

    @Test
    void enrollEmployeeRejectsAlreadyActiveEnrollment() {
        when(employeeRepository.findByCustomerIdAndActive("cust-1", true))
                .thenReturn(Optional.of(CorporateEmployeeEntity.builder().id("emp-1").customerId("cust-1").build()));

        EnrollEmployeeRequest req = new EnrollEmployeeRequest("cust-1", "acc-1", "CC1", "E100");

        assertThatThrownBy(() -> corporateService.enrollEmployee(req))
                .isInstanceOf(CustomerServiceException.class);
    }

    @Test
    void enrollEmployeeRejectsUnknownAccount() {
        when(employeeRepository.findByCustomerIdAndActive("cust-1", true)).thenReturn(Optional.empty());
        when(accountRepository.findById("missing-acc")).thenReturn(Optional.empty());

        EnrollEmployeeRequest req = new EnrollEmployeeRequest("cust-1", "missing-acc", "CC1", "E100");

        assertThatThrownBy(() -> corporateService.enrollEmployee(req))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void enrollEmployeeSucceedsWhenAccountExistsAndNoActiveEnrollment() {
        when(employeeRepository.findByCustomerIdAndActive("cust-1", true)).thenReturn(Optional.empty());
        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(CorporateAccountEntity.builder().id("acc-1").build()));
        when(employeeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = corporateService.enrollEmployee(new EnrollEmployeeRequest("cust-1", "acc-1", "CC1", "E100"));

        assertThat(response.customerId()).isEqualTo("cust-1");
        assertThat(response.corporateAccountId()).isEqualTo("acc-1");
        assertThat(response.active()).isTrue();
    }

    @Test
    void getCorporateForCustomerThrowsWhenNoActiveEnrollment() {
        when(employeeRepository.findByCustomerIdAndActive("cust-none", true)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> corporateService.getCorporateForCustomer("cust-none"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getCorporateForCustomerReturnsAccountAndEmployee() {
        when(employeeRepository.findByCustomerIdAndActive("cust-1", true)).thenReturn(
                Optional.of(CorporateEmployeeEntity.builder().id("emp-1").customerId("cust-1").corporateAccountId("acc-1").build()));
        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(CorporateAccountEntity.builder().id("acc-1").name("Acme").build()));

        var response = corporateService.getCorporateForCustomer("cust-1");

        assertThat(response.account().name()).isEqualTo("Acme");
        assertThat(response.employee().customerId()).isEqualTo("cust-1");
    }

    @Test
    void deactivateEmployeeThrowsWhenNoActiveEnrollment() {
        when(employeeRepository.findByCustomerIdAndActive("cust-none", true)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> corporateService.deactivateEmployee("cust-none"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deactivateEmployeeSetsActiveFalse() {
        CorporateEmployeeEntity employee = CorporateEmployeeEntity.builder().id("emp-1").customerId("cust-1").active(true).build();
        when(employeeRepository.findByCustomerIdAndActive("cust-1", true)).thenReturn(Optional.of(employee));
        when(employeeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = corporateService.deactivateEmployee("cust-1");

        assertThat(response.active()).isFalse();
    }

    @Test
    void getAccountDetailsThrowsWhenAccountMissing() {
        when(accountRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> corporateService.getAccountDetails("missing"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getAccountDetailsReturnsAccountAndItsEmployees() {
        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(CorporateAccountEntity.builder().id("acc-1").name("Acme").build()));
        when(employeeRepository.findByCorporateAccountId("acc-1")).thenReturn(List.of(
                CorporateEmployeeEntity.builder().id("emp-1").customerId("cust-1").corporateAccountId("acc-1").build()));

        var response = corporateService.getAccountDetails("acc-1");

        assertThat(response.account().name()).isEqualTo("Acme");
        assertThat(response.employees()).hasSize(1);
    }
}
