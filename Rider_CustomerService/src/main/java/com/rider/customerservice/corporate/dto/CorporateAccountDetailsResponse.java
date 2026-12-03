package com.rider.customerservice.corporate.dto;

import java.util.List;

/** Ported from CorporateService#getAccountDetails' {account, employees} map. */
public record CorporateAccountDetailsResponse(
        CorporateAccountResponse account,
        List<CorporateEmployeeResponse> employees
) {
}
