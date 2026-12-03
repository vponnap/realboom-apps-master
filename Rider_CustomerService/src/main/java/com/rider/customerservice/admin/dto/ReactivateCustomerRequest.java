package com.rider.customerservice.admin.dto;

import com.rider.customerservice.admin.AdminCustomerConstants;
import jakarta.validation.constraints.Size;

public record ReactivateCustomerRequest(@Size(max = AdminCustomerConstants.MAX_ADMIN_USER_ID_LENGTH) String adminUserId) {
}
