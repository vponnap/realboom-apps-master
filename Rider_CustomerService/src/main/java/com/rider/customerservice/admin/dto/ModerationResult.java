package com.rider.customerservice.admin.dto;

/**
 * Customer view before and after a status change, so the audit event can carry both.
 *
 * @param tenantId the organization the customer belongs to (null for a record stored before organizations)
 */
public record ModerationResult(AdminCustomerResponse before, AdminCustomerResponse after, String tenantId) {
}
