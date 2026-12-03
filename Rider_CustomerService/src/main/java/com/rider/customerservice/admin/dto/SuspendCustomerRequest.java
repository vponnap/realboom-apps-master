package com.rider.customerservice.admin.dto;

import com.rider.customerservice.admin.AdminCustomerConstants;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** {@code until == null} = suspended indefinitely (until an admin reactivates). */
public record SuspendCustomerRequest(
        @Size(max = AdminCustomerConstants.MAX_REASON_LENGTH) String reason,
        @Size(max = AdminCustomerConstants.MAX_ADMIN_USER_ID_LENGTH) String adminUserId,
        Instant until
) {
}
