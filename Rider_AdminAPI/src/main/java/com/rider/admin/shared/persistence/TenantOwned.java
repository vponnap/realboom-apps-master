package com.rider.admin.shared.persistence;
/** Only Admin-owned business documents implement this; global UAM overlays remain unchanged. */
public interface TenantOwned {
 String getId();
 String getTenantId();
 void setTenantId(String tenantId);
}

