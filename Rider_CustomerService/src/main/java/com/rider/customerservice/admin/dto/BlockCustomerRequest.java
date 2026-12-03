package com.rider.customerservice.admin.dto;

import com.rider.customerservice.admin.AdminCustomerConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Block (suspend) a customer. The reason is mandatory because it is shown to support staff and kept in the
 * audit trail; {@code until == null} blocks until an admin unblocks. The acting admin comes from the token.
 */
public record BlockCustomerRequest(
        @NotBlank @Size(max = AdminCustomerConstants.MAX_REASON_LENGTH) String reason,
        Instant until
) {
}
