package com.rider.customerservice.admin.dto;

import com.rider.customerservice.admin.AdminCustomerConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Unblock (reactivate) a customer; the reason is mandatory and goes to the audit trail. */
public record UnblockCustomerRequest(
        @NotBlank @Size(max = AdminCustomerConstants.MAX_REASON_LENGTH) String reason
) {
}
