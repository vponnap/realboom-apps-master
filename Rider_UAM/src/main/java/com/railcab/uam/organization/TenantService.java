package com.railcab.uam.organization;

import com.railcab.uam.common.UamException;
import com.railcab.uam.enums.UamEnums.TenantStatus;
import com.railcab.uam.feature.management.ManagementPageSupport;
import com.railcab.uam.helper.AuditInfo;
import com.railcab.uam.identity.IdentityProviderSyncService;
import com.railcab.uam.organization.repository.TenantRepository;
import com.railcab.uam.common.PageResult;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class TenantService implements TenantServiceUseCase {
    private final TenantRepository tenantRepository;
    private final IdentityProviderSyncService identityProviderSyncService;

    public TenantService(TenantRepository tenantRepository, IdentityProviderSyncService identityProviderSyncService) {
        this.tenantRepository = tenantRepository;
        this.identityProviderSyncService = identityProviderSyncService;
    }

    public CreateOutput create(CreateInput input) {
        UpsertOrganizationRequest request = input.request();
        String code = normalizeCode(request.code());
        tenantRepository.findByCodeIgnoreCase(code).ifPresent(existing -> {
            throw UamException.conflict("Organization already exists");
        });
        LocalDateTime now = LocalDateTime.now();
        Tenant tenant = Tenant.builder()
                .code(code)
                .name(defaultName(request.name(), code))
                .description(normalizeOptional(request.description()))
                .type(request.type())
                .status(request.status() == null ? TenantStatus.ACTIVE : request.status())
                .supportEmail(normalizeOptional(request.supportEmail()))
                .supportPhone(normalizeOptional(request.supportPhone()))
                .maxUsers(request.maxUsers())
                .maxApplications(request.maxApplications())
                .currency(OrganizationRegionalSettings.currency(request.currency()))
                .country(OrganizationRegionalSettings.country(request.country()))
                .timeZone(OrganizationRegionalSettings.timeZone(request.timeZone()))
                .defaultLanguage(request.defaultLanguage())
                .settings(withOpenForSelfSignup(withDataScope(null, request.dataScope()), request.openForSelfSignup()))
                .active(true)
                .audit(AuditInfo.builder().createdAt(now).updatedAt(now).build())
                .build();
        Tenant saved = tenantRepository.save(tenant);
        identityProviderSyncService.syncOrganization(saved);
        return new CreateOutput(saved);
    }

    public UpdateOutput update(UpdateInput input) {
        String id = input.id();
        UpsertOrganizationRequest request = input.request();
        Tenant tenant = get(new GetInput(id)).tenant();
        String code = normalizeCode(request.code());
        tenantRepository.findByCodeIgnoreCase(code)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw UamException.conflict("Organization already exists");
                });
        tenant.setCode(code);
        tenant.setName(defaultName(request.name(), code));
        tenant.setDescription(normalizeOptional(request.description()));
        // The type is informational and no longer asked for on the form: an update that leaves it out keeps what was set.
        if (request.type() != null) {
            tenant.setType(request.type());
        }
        tenant.setStatus(request.status() == null ? tenant.getStatus() : request.status());
        tenant.setSupportEmail(normalizeOptional(request.supportEmail()));
        tenant.setSupportPhone(normalizeOptional(request.supportPhone()));
        tenant.setMaxUsers(request.maxUsers());
        tenant.setMaxApplications(request.maxApplications());
        if (request.dataScope() != null) {
            tenant.setSettings(withDataScope(tenant.getSettings(), request.dataScope()));
        }
        if (request.openForSelfSignup() != null) {
            tenant.setSettings(withOpenForSelfSignup(tenant.getSettings(), request.openForSelfSignup()));
        }
        // Regional settings: a value left out keeps the current one, so an older screen never clears them.
        if (request.currency() != null && !request.currency().isBlank()) {
            tenant.setCurrency(OrganizationRegionalSettings.currency(request.currency()));
        }
        if (request.country() != null && !request.country().isBlank()) {
            tenant.setCountry(OrganizationRegionalSettings.country(request.country()));
        }
        if (request.timeZone() != null && !request.timeZone().isBlank()) {
            tenant.setTimeZone(OrganizationRegionalSettings.timeZone(request.timeZone()));
        }
        if (request.defaultLanguage() != null) {
            tenant.setDefaultLanguage(request.defaultLanguage());
        }
        if (tenant.getAudit() != null) {
            tenant.getAudit().setUpdatedAt(LocalDateTime.now());
        }
        Tenant saved = tenantRepository.save(tenant);
        identityProviderSyncService.syncOrganization(saved);
        return new UpdateOutput(saved);
    }

    public GetOutput get(GetInput input) {
        Tenant tenant = tenantRepository.findById(input.id()).orElseThrow(() -> UamException.notFound("Organization not found"));
        return new GetOutput(tenant);
    }

    public ListOutput list(ListInput input) {
        return new ListOutput(tenantRepository.findAll(Sort.by(Sort.Direction.ASC, "code")));
    }

    public ListPageOutput list(ListPageInput input) {
        var pageable = ManagementPageSupport.page(input.page(), input.size(), "code");
        if (StringUtils.hasText(input.code()) || StringUtils.hasText(input.name())
                || input.type() != null || input.status() != null) {
            return new ListPageOutput(PageResult.from(
                    tenantRepository.search(input.code(), input.name(), input.type(), input.status(), pageable)));
        }
        return new ListPageOutput(PageResult.from(tenantRepository.findAll(pageable)));
    }

    public DeleteOutput delete(DeleteInput input) {
        Tenant tenant = get(new GetInput(input.id())).tenant();
        identityProviderSyncService.deleteOrganization(tenant);
        tenantRepository.delete(tenant);
        return new DeleteOutput();
    }

    private String normalizeCode(String value) {
        if (!StringUtils.hasText(value)) {
            throw new UamException("Organization code is required");
        }
        return value.trim().toUpperCase();
    }

    private String defaultName(String value, String code) {
        return StringUtils.hasText(value) ? value.trim() : code;
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /** The organization's settings with the data scope set; the other settings are kept. A blank value keeps the default (whole organization). */
    private static java.util.Map<String, Object> withDataScope(java.util.Map<String, Object> current, String dataScope) {
        java.util.Map<String, Object> settings = current == null ? new java.util.HashMap<>() : new java.util.HashMap<>(current);
        settings.put(OrganizationConstants.DATA_SCOPE_KEY,
                dataScope == null || dataScope.isBlank() ? DataScopeMode.ORGANIZATION.name() : dataScope.trim().toUpperCase(java.util.Locale.ROOT));
        return settings;
    }

    /** The settings with the self-signup opt-in set (a null value leaves the settings as they are); the other settings are kept. */
    private static java.util.Map<String, Object> withOpenForSelfSignup(java.util.Map<String, Object> current, Boolean open) {
        if (open == null) {
            return current;
        }
        java.util.Map<String, Object> settings = current == null ? new java.util.HashMap<>() : new java.util.HashMap<>(current);
        settings.put(OrganizationConstants.OPEN_FOR_SELF_SIGNUP_KEY, open);
        return settings;
    }
}
