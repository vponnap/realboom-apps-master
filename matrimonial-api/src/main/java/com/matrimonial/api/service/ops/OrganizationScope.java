package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.domain.MutualMatch;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.domain.User;

import java.util.List;
import java.util.Set;

/**
 * The part of the data an analytics request may count: everything, or only the members of one organization and what they did.
 * Each filter keeps the rows whose owner (the member, or the member's profile) belongs to the organization.
 *
 * @param everyone   true when nothing is left out
 * @param userIds    the organization's member accounts
 * @param profileIds the organization's profiles
 */
record OrganizationScope(boolean everyone, Set<String> userIds, Set<String> profileIds) {

    static final OrganizationScope EVERYONE = new OrganizationScope(true, Set.of(), Set.of());

    List<User> users(List<User> rows) {
        return everyone ? rows : rows.stream().filter(user -> userIds.contains(user.getId())).toList();
    }

    List<Profile> profiles(List<Profile> rows) {
        return everyone ? rows : rows.stream().filter(profile -> profileIds.contains(profile.getId())).toList();
    }

    List<Interest> interests(List<Interest> rows) {
        return everyone ? rows : rows.stream().filter(interest -> profileIds.contains(interest.getSenderProfileId())).toList();
    }

    List<MutualMatch> matches(List<MutualMatch> rows) {
        return everyone ? rows : rows.stream().filter(match -> profileIds.contains(match.getProfileAId())).toList();
    }

    List<Report> reports(List<Report> rows) {
        return everyone ? rows : rows.stream().filter(report -> profileIds.contains(report.getReportedProfileId())).toList();
    }

    /** Decisions taken by the organization's own ops staff. */
    List<AuditLog> audit(List<AuditLog> rows) {
        return everyone ? rows : rows.stream().filter(log -> log.getActorUserId() != null && userIds.contains(log.getActorUserId())).toList();
    }

    List<PaymentTransaction> payments(List<PaymentTransaction> rows) {
        return everyone ? rows : rows.stream().filter(payment -> profileIds.contains(payment.getProfileId())).toList();
    }

    List<Refund> refunds(List<Refund> rows) {
        return everyone ? rows : rows.stream().filter(refund -> profileIds.contains(refund.getProfileId())).toList();
    }
}
