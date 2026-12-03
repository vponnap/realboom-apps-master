package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Complaint;
import com.matrimonial.api.domain.ComplaintStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Port for customers' complaints. */
public interface ComplaintRepository {
    Complaint save(Complaint complaint);

    Optional<Complaint> findById(String id);

    /** The customer's own complaints, newest first. */
    List<Complaint> findByCustomerUserId(String customerUserId, int limit);

    /** Complaints of an organization not in the given status, newest first; limited to these franchises, or every franchise when none are given. */
    List<Complaint> findForStaff(String tenantId, Collection<String> franchiseIds, ComplaintStatus excludedStatus, int limit);

    /** Open complaints whose franchise deadline passed before {@code now} (every organization; for the background escalation). */
    List<Complaint> findFranchiseOverdue(java.time.Instant now, int limit);
}
