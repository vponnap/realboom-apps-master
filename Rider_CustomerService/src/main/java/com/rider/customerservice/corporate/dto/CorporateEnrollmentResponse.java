package com.rider.customerservice.corporate.dto;

/** Ported from CorporateService#getCorporateForCustomer's {account, employee} map. */
public record CorporateEnrollmentResponse(
        CorporateAccountResponse account,
        CorporateEmployeeResponse employee
) {
}
