package com.railcab.reports.setup.merchant.repository;

/**
 * Optional equality filters for {@link com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry}
 * search -- mirrors the dynamic filter fields {@code MerchantServiceImpl.getMerchantDirectory}
 * previously built ad hoc from a request map. Any field left null is not filtered on.
 */
public record MerchantDirectorySearchFilter(
        String productName,
        String merchantId,
        String mid,
        String merchantName,
        String merchantStatus,
        String status,
        String tenantId,
        String organizationId
) {
}
