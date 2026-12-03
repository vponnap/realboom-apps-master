package com.railcab.reports.execution;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.security.ReportsPrincipal;
import com.railcab.reports.security.ReportsSecurityProperties;
import com.railcab.reports.security.ReportsSecurityProperties.UnresolvedRestrictionPolicy;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.util.security.SecurityContextUtil;

/**
 * Decides which reports a caller may see, from the visibility settings stored on each report
 * ({@code visibleToAll}, {@code allowedUsers}, {@code allowedRoles}, {@code allowedDepartments},
 * {@code allowedUserGroups}).
 *
 * <p>This is a data-dependent rule inside the service; whether the caller may use the endpoint at all is the gateway's
 * privilege check. The rules, in order:
 * <ol>
 *   <li>No caller (a scheduled or queued run, not an HTTP request): allowed, as before.</li>
 *   <li>The caller is elevated ({@code X-User-Elevated}, the platform elevated-access privilege): allowed. This replaces
 *       the original admin role names.</li>
 *   <li>The report is open (visible to all, or no restriction set): allowed.</li>
 *   <li>The caller's user id is in {@code allowedUsers}, or one of the caller's roles is in {@code allowedRoles}: allowed.</li>
 *   <li>The report is restricted by department or user group: those attributes are no longer available to this service
 *       (the original read them from the identity provider), so the answer follows
 *       {@code railcab.reports.security.unresolved-restriction-policy}: denied by default.</li>
 * </ol>
 * Otherwise denied.
 */
@Service
public class ReportAccessScopeService {

    private final ReportsSecurityProperties securityProperties;

    public ReportAccessScopeService(ReportsSecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    public boolean canAccess(ReportSpec spec) {
        return canAccess(spec, SecurityContextUtil.currentUserOrNull());
    }

    public boolean canAccess(ReportsMetadata metadata) {
        return canAccess(metadata, SecurityContextUtil.currentUserOrNull());
    }

    public ReportsConfiguration filterConfiguration(ReportsConfiguration config) {
        if (config == null || config.getReportSpecifications() == null) {
            return config;
        }
        List<ReportSpec> visibleSpecs = config.getReportSpecifications().stream()
                .filter(Objects::nonNull)
                .filter(this::canAccess)
                .toList();
        config.setReportSpecifications(visibleSpecs);
        return config;
    }

    public boolean canAccessSnapshot(Map<String, Object> snapshot) {
        if (snapshot == null) {
            return false;
        }
        return canAccessSnapshot(
                asBoolean(snapshot.get("visibleToAll")),
                asStringList(snapshot.get("allowedDepartments")),
                asStringList(snapshot.get("allowedUserGroups")),
                asStringList(snapshot.get("allowedUsers")),
                asStringList(snapshot.get("allowedRoles")));
    }

    public boolean canAccessSnapshot(Boolean visibleToAll, List<String> departments, List<String> groups,
            List<String> users, List<String> roles) {
        return allowed(SecurityContextUtil.currentUserOrNull(), visibleToAll, departments, groups, users, roles);
    }

    public boolean canAccess(ReportSpec spec, ReportsPrincipal user) {
        if (spec == null) {
            return false;
        }
        return allowed(user, spec.getVisibleToAll(), spec.getAllowedDepartments(), spec.getAllowedUserGroups(),
                spec.getAllowedUsers(), spec.getAllowedRoles());
    }

    public boolean canAccess(ReportsMetadata metadata, ReportsPrincipal user) {
        if (metadata == null) {
            return false;
        }
        return allowed(user, metadata.getVisibleToAll(), metadata.getAllowedDepartments(),
                metadata.getAllowedUserGroups(), metadata.getAllowedUsers(), metadata.getAllowedRoles());
    }

    private boolean allowed(ReportsPrincipal user, Boolean visibleToAll, List<String> departments,
            List<String> groups, List<String> users, List<String> roles) {
        if (user == null || user.elevated()) {
            return true;
        }
        if (isOpenAccess(visibleToAll, departments, groups, users, roles)) {
            return true;
        }
        if (containsIgnoreCase(users, user.userId()) || intersects(normalizeRoles(roles), normalizeRoles(user.roles()))) {
            return true;
        }
        boolean restrictedByUnresolvableAttribute = !isEmpty(departments) || !isEmpty(groups);
        return restrictedByUnresolvableAttribute
                && securityProperties.unresolvedRestrictionPolicy() == UnresolvedRestrictionPolicy.ALLOW;
    }

    private boolean isOpenAccess(Boolean visibleToAll, List<String> departments, List<String> groups,
            List<String> users, List<String> roles) {
        return visibleToAll == null || Boolean.TRUE.equals(visibleToAll)
                || (isEmpty(departments) && isEmpty(groups) && isEmpty(users) && isEmpty(roles));
    }

    private boolean isEmpty(List<String> values) {
        return values == null || values.isEmpty();
    }

    private boolean containsIgnoreCase(List<String> values, String candidate) {
        return candidate != null && values != null && values.stream()
                .filter(Objects::nonNull)
                .anyMatch(value -> value.equalsIgnoreCase(candidate));
    }

    private boolean intersects(List<String> configured, List<String> userValues) {
        if (isEmpty(configured) || isEmpty(userValues)) {
            return false;
        }
        Set<String> normalized = new HashSet<>(configured.stream()
                .filter(Objects::nonNull)
                .map(this::normalize)
                .toList());
        return userValues.stream()
                .filter(Objects::nonNull)
                .map(this::normalize)
                .anyMatch(normalized::contains);
    }

    private List<String> normalizeRoles(List<String> roles) {
        if (roles == null) {
            return List.of();
        }
        return roles.stream()
                .filter(Objects::nonNull)
                .map(role -> role.startsWith("ROLE_") ? role.substring(5) : role)
                .toList();
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private Boolean asBoolean(Object value) {
        return value instanceof Boolean booleanValue ? booleanValue : null;
    }

    private List<String> asStringList(Object value) {
        if (value instanceof List<?> values) {
            return values.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .toList();
        }
        if (value instanceof String stringValue && !stringValue.isBlank()) {
            return List.of(stringValue);
        }
        return List.of();
    }
}
