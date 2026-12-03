package com.railcab.uam.organization.membership;

/** A membership together with who the member is, as the members list shows it. */
public record MemberView(TenantMembership membership, String userName, String email, String displayName, String employeeCode) {
}
