package com.railcab.uam.securitypolicy.persistence.jpa;

import java.time.LocalDateTime;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.uam.helper.AccountPolicy;
import com.railcab.uam.helper.ApiSecurityPolicy;
import com.railcab.uam.helper.AuditInfo;
import com.railcab.uam.helper.LoginPolicy;
import com.railcab.uam.helper.MfaPolicy;
import com.railcab.uam.helper.PasswordPolicy;
import com.railcab.uam.helper.SessionPolicy;
import com.railcab.uam.util.AccountPolicyAttributeConverter;
import com.railcab.uam.util.ApiSecurityPolicyAttributeConverter;
import com.railcab.uam.util.LoginPolicyAttributeConverter;
import com.railcab.uam.util.MfaPolicyAttributeConverter;
import com.railcab.uam.util.PasswordPolicyAttributeConverter;
import com.railcab.uam.util.SessionPolicyAttributeConverter;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "security_policies", uniqueConstraints = @UniqueConstraint(name = "uk_tenant_application", columnNames = {"tenant_id", "application_id"}))
public class SecurityPolicyEntity {

    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    private String tenantId;

    private String applicationId;

    @NotBlank
    private String name;

    private String description;

    @Convert(converter = PasswordPolicyAttributeConverter.class)
    @Column(columnDefinition = "TEXT")
    private PasswordPolicy passwordPolicy;

    @Convert(converter = LoginPolicyAttributeConverter.class)
    @Column(columnDefinition = "TEXT")
    private LoginPolicy loginPolicy;

    @Convert(converter = SessionPolicyAttributeConverter.class)
    @Column(columnDefinition = "TEXT")
    private SessionPolicy sessionPolicy;

    @Convert(converter = MfaPolicyAttributeConverter.class)
    @Column(columnDefinition = "TEXT")
    private MfaPolicy mfaPolicy;

    @Convert(converter = ApiSecurityPolicyAttributeConverter.class)
    @Column(columnDefinition = "TEXT")
    private ApiSecurityPolicy apiSecurityPolicy;

    @Convert(converter = AccountPolicyAttributeConverter.class)
    @Column(columnDefinition = "TEXT")
    private AccountPolicy accountPolicy;

    @Builder.Default
    private Boolean active = true;

    @Builder.Default
    private Boolean systemPolicy = false;

    private LocalDateTime effectiveFrom;

    private LocalDateTime effectiveUntil;

    @Embedded
    private AuditInfo audit;
}
