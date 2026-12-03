package com.rider.admin.driver.service;

import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.integration.onboarding.OnboardingServiceClient;
import com.rider.admin.shared.exception.riderException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Shows a driver's background verification as completed once onboarding approved them: the driver went through every review
 * step (documents, then final approval) and the account was created. Rider_OnboardingService owns that fact, so it is asked
 * each time rather than copied here. Only rows still "pending" are asked about; a BGV an admin cleared stays "cleared". When
 * onboarding cannot answer, those rows say "unknown" instead of a "pending" that may be wrong.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DriverBgvResolver {

    private final OnboardingServiceClient onboarding;

    /** Updates the BGV status of the given admin rows in place. */
    public void apply(Collection<Map<String, Object>> rows) {
        List<Map<String, Object>> pending = rows.stream()
                .filter(row -> DriverBgvConstants.PENDING.equals(row.get(DriverBgvConstants.BGV_STATUS_FIELD)))
                .filter(row -> accountId(row) != null)
                .toList();
        if (pending.isEmpty()) {
            return;
        }
        Set<String> approved;
        try {
            approved = onboarding.approvedSubjects(IntegrationConstants.ONBOARDING_DRIVER_TYPE,
                    pending.stream().map(DriverBgvResolver::accountId).filter(Objects::nonNull).toList());
        } catch (riderException e) {
            log.warn("Onboarding could not say which drivers finished onboarding; their BGV is shown as unknown: {}", e.getMessage());
            pending.forEach(row -> row.put(DriverBgvConstants.BGV_STATUS_FIELD, DriverBgvConstants.UNKNOWN));
            return;
        }
        pending.stream().filter(row -> approved.contains(accountId(row)))
                .forEach(row -> row.put(DriverBgvConstants.BGV_STATUS_FIELD, DriverBgvConstants.COMPLETED));
    }

    /** The driver's account id as onboarding knows it: the Dispatch id when the row has one, otherwise its own id. */
    private static String accountId(Map<String, Object> row) {
        Object dispatchId = row.get(DriverBgvConstants.DISPATCH_ID_FIELD);
        Object id = dispatchId != null ? dispatchId : row.get(DriverBgvConstants.ID_FIELD);
        return id == null || id.toString().isBlank() ? null : id.toString();
    }
}
