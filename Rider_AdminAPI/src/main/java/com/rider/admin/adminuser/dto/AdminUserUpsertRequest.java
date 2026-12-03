package com.rider.admin.adminuser.dto;

import lombok.Data;

import java.util.List;

/** Incoming body from Rider_AdminWeb's admin-user-dialog.ts (create and update). */
@Data
public class AdminUserUpsertRequest {
    private String fullName;
    private String email;
    private String role;
    private List<String> permissions;
    /** Plaintext password -- despite the name, the frontend never actually hashes this client-side. */
    private String hashedPassword;
    /** 10-digit Indian mobile number, required by UAM on create; unused/ignored on update. */
    private String phone;
}
