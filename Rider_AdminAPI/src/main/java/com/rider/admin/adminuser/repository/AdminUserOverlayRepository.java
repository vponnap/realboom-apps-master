package com.rider.admin.adminuser.repository;

import com.rider.admin.adminuser.model.AdminUserOverlay;

import java.util.List;
import java.util.Map;

/** Persistence port for admin-panel overlay fields on top of a UAM user account. */
public interface AdminUserOverlayRepository {

    AdminUserOverlay save(AdminUserOverlay overlay);

    AdminUserOverlay findByIdOrDefault(String uamUserId);

    /** Bulk lookup for list()/get() -- missing entries are simply absent from the result map. */
    Map<String, AdminUserOverlay> findByIds(List<String> uamUserIds);

    void deleteById(String uamUserId);
}
