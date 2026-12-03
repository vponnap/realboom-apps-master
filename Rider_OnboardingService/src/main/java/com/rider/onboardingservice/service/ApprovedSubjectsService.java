package com.rider.onboardingservice.service;

import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Which of a list of accounts have an approved submission of one onboarding type: the submission went through every review
 * step and the account was created. Lets another service show that fact (for example Rider_AdminAPI marking a driver's
 * background verification as completed) without keeping a copy of it. Limited to the caller's organization, like every read.
 */
@Service
@RequiredArgsConstructor
public class ApprovedSubjectsService {

    private final OnboardingSubmissionRepository submissions;

    /** The ids among {@code subjectIds} with an APPROVED submission of {@code typeCode}; empty when none is asked about. */
    @Transactional(readOnly = true)
    public Set<String> approvedSubjects(String typeCode, Collection<String> subjectIds) {
        if (!StringUtils.hasText(typeCode)) {
            throw new OnboardingException(ApprovedSubjectsConstants.MSG_TYPE_REQUIRED);
        }
        List<String> ids = subjectIds == null ? List.of() : subjectIds.stream().filter(StringUtils::hasText).map(String::trim).distinct().toList();
        if (ids.size() > ApprovedSubjectsConstants.MAX_SUBJECT_IDS) {
            throw new OnboardingException(ApprovedSubjectsConstants.MSG_TOO_MANY);
        }
        if (ids.isEmpty()) {
            return Set.of();
        }
        TenantAccess.Scope scope = TenantAccess.scope();
        List<String> approved = submissions.findApprovedSubjectIds(typeCode.trim().toUpperCase(Locale.ROOT), ids,
                scope.unrestricted(), scope.hasTenant() ? scope.tenantId() : "");
        Set<String> out = new LinkedHashSet<>();
        approved.stream().filter(Objects::nonNull).forEach(out::add);
        return out;
    }
}
