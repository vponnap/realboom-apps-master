package com.rider.customerservice.corporate.dto;

import com.rider.customerservice.corporate.entity.CorporateEmployeeEntity;

public record CorporateEmployeeResponse(
        String id,
        String customerId,
        String corporateAccountId,
        String costCenter,
        String employeeCode,
        Boolean active,
        String enrolledAt
) {
    public static CorporateEmployeeResponse from(CorporateEmployeeEntity employee) {
        return new CorporateEmployeeResponse(
                employee.getId(),
                employee.getCustomerId(),
                employee.getCorporateAccountId(),
                employee.getCostCenter(),
                employee.getEmployeeCode(),
                employee.getActive(),
                employee.getEnrolledAt() != null ? employee.getEnrolledAt().toString() : null
        );
    }
}
