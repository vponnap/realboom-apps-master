package com.rider.customerservice.corporate.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Ported field-for-field from Rider_BookingsAPI's corporate/CorporateEmployee.java. */
@Entity
@Table(name = "corporate_employees")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CorporateEmployeeEntity {

    @Id
    private String id;

    private String customerId;

    /** The organization this record belongs to (the creating caller's session organization); null for records stored before organizations. */
    private String tenantId;
    private String corporateAccountId;
    private String costCenter;
    private String employeeCode;

    @Builder.Default
    private Boolean active = Boolean.TRUE;

    private LocalDateTime enrolledAt;
}
