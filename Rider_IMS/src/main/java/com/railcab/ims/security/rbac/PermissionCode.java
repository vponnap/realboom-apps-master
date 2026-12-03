package com.railcab.ims.security.rbac;

/**
 * §3.4: "An atomic verb on an object... The catalog is fixed in code; permissions cannot be
 * created at runtime." Mirrors the capability rows in §3.2's role capability matrix.
 */
public enum PermissionCode {
    CREATE_ITEM, APPROVE_ITEM, RECEIVE_GOODS, PUTAWAY, PICK_PACK, DESPATCH, ADJUST_STOCK,
    APPROVE_VARIANCE, COUNT_ENTRY, RELEASE_QA_HOLD, SCRAP_STOCK, SET_STOCK_POLICY,
    RELEASE_PO_PROPOSAL, CHANGE_COST_METHOD, CLOSE_PERIOD, CONFIGURE_ROLES, VIEW_AUDIT_TRAIL
}
