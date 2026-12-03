package com.rider.admin.adminuser.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/** Wire shape expected by Rider_AdminWeb's AdminUserRecord (admin-users.ts). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserRecord {
    private String id;
    private String fullName;
    private String email;
    private String role;
    private boolean active;
    private boolean totpEnabled;
    private boolean forcePasswordChange;
    private List<String> permissions;
    private Instant lastLoginAt;
    private Instant createdAt;
}
