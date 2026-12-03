package com.railcab.train.admin.account.dto;

/** A linked IRCTC account as the admin list shows it (never includes a password). */
public record IrctcAccountAdminItem(Long id, String userId, String userName, String userPhone, String irctcUserLogin,
                                    boolean isPrimary, String status, String createdAt, String updatedAt) {
}
