package com.railcab.train.admin.account;

import com.railcab.train.admin.account.dto.IrctcAccountAdminListResponse;

/** Admin read view of linked IRCTC accounts. */
public interface AdminAccountUseCase {

    /**
     * @param page     one-based page, default 1
     * @param pageSize page size, default 20, max 100
     * @param status   All, Active or Deleted
     * @param query    text matched against the IRCTC login and the owner's user id
     * @return one page with tab counts
     */
    IrctcAccountAdminListResponse list(Integer page, Integer pageSize, String status, String query);
}
