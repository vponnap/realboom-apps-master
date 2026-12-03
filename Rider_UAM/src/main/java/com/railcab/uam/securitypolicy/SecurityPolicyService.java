package com.railcab.uam.securitypolicy;

import com.railcab.uam.common.UamException;
import com.railcab.uam.feature.management.ManagementPageSupport;
import com.railcab.uam.helper.AuditInfo;
import com.railcab.uam.security.TenantGuard;
import com.railcab.uam.securitypolicy.repository.SecurityPolicyRepository;
import com.railcab.uam.common.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class SecurityPolicyService implements SecurityPolicyServiceUseCase {
    private final SecurityPolicyRepository securityPolicyRepository;

    public SecurityPolicyService(SecurityPolicyRepository securityPolicyRepository) {
        this.securityPolicyRepository = securityPolicyRepository;
    }

    public CreateOutput create(CreateInput input) {
        UpsertSecurityPolicyRequest request = input.request();
        SecurityPolicyValidator.validate(request);
        String tenantId = normalizeOptional(request.tenantId());
        String applicationId = normalizeOptional(request.applicationId());
        securityPolicyRepository.findByTenantIdAndApplicationId(tenantId, applicationId).ifPresent(existing -> {
            throw UamException.conflict("Security policy already exists for this tenant/application");
        });
        LocalDateTime now = LocalDateTime.now();
        SecurityPolicy policy = SecurityPolicy.builder()
                .tenantId(tenantId)
                .applicationId(applicationId)
                .name(normalizeRequired(request.name()))
                .description(normalizeOptional(request.description()))
                .passwordPolicy(request.passwordPolicy())
                .loginPolicy(request.loginPolicy())
                .sessionPolicy(request.sessionPolicy())
                .mfaPolicy(request.mfaPolicy())
                .apiSecurityPolicy(request.apiSecurityPolicy())
                .accountPolicy(request.accountPolicy())
                .active(true)
                .audit(AuditInfo.builder().createdAt(now).updatedAt(now).build())
                .build();
        return new CreateOutput(securityPolicyRepository.save(policy));
    }

    public UpdateOutput update(UpdateInput input) {
        String id = input.id();
        UpsertSecurityPolicyRequest request = input.request();
        SecurityPolicyValidator.validate(request);
        SecurityPolicy policy = get(new GetInput(id)).policy();
        String tenantId = normalizeOptional(request.tenantId());
        String applicationId = normalizeOptional(request.applicationId());
        securityPolicyRepository.findByTenantIdAndApplicationId(tenantId, applicationId)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw UamException.conflict("Security policy already exists for this tenant/application");
                });
        policy.setTenantId(tenantId);
        policy.setApplicationId(applicationId);
        policy.setName(normalizeRequired(request.name()));
        policy.setDescription(normalizeOptional(request.description()));
        policy.setPasswordPolicy(request.passwordPolicy());
        policy.setLoginPolicy(request.loginPolicy());
        policy.setSessionPolicy(request.sessionPolicy());
        policy.setMfaPolicy(request.mfaPolicy());
        policy.setApiSecurityPolicy(request.apiSecurityPolicy());
        policy.setAccountPolicy(request.accountPolicy());
        if (policy.getAudit() != null) {
            policy.getAudit().setUpdatedAt(LocalDateTime.now());
        }
        return new UpdateOutput(securityPolicyRepository.save(policy));
    }

    public GetOutput get(GetInput input) {
        SecurityPolicy policy = securityPolicyRepository.findById(input.id())
                .orElseThrow(() -> UamException.notFound("Security policy not found"));
        TenantGuard.assertAccessible(policy.getTenantId());
        return new GetOutput(policy);
    }

    public ListOutput list(ListInput input) {
        return new ListOutput(securityPolicyRepository.findAll());
    }

    public ListPageOutput list(ListPageInput input) {
        var pageable = ManagementPageSupport.page(input.page(), input.size(), "name");
        if (StringUtils.hasText(input.name()) || StringUtils.hasText(input.tenantId())) {
            return new ListPageOutput(PageResult.from(securityPolicyRepository.search(input.name(), input.tenantId(), pageable)));
        }
        return new ListPageOutput(PageResult.from(securityPolicyRepository.findAll(pageable)));
    }

    public DeleteOutput delete(DeleteInput input) {
        securityPolicyRepository.delete(get(new GetInput(input.id())).policy());
        return new DeleteOutput();
    }

    private String normalizeRequired(String value) {
        if (!StringUtils.hasText(value)) {
            throw new UamException("Security policy name is required");
        }
        return value.trim();
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
