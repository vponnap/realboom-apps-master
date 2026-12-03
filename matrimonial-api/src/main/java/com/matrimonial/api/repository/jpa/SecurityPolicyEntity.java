package com.matrimonial.api.repository.jpa;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "security_policy")
public class SecurityPolicyEntity {

    @Id
    private String id;

    @Min(5)
    @Max(120)
    private int sessionTimeoutMinutes;

    @Min(30)
    @Max(365)
    private int passwordRotationDays;

    private boolean forcePasswordChangeOnFirstLogin;

    @NotNull
    private Instant updatedAt;

    private String updatedByUserId;
}
