package com.rider.customerservice.corporate.dto;

/** Ported from Rider_BookingsAPI's corporate/dto/EnrollEmployeeRequest.java. */
public record EnrollEmployeeRequest(
        String customerId,
        String corporateAccountId,
        String costCenter,
        String employeeCode
) {
}
