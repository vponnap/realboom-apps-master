package com.railcab.train.admin.account;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.account.repository.IrctcAccountStatusCountRow;
import com.railcab.train.admin.AdminConstants;
import com.railcab.train.admin.AdminPaging;
import com.railcab.train.admin.OwnerLookup;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.account.dto.IrctcAccountAdminItem;
import com.railcab.train.admin.account.dto.IrctcAccountAdminListResponse;
import com.railcab.train.common.PageResult;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Admin read view of linked IRCTC accounts. */
@Service
public class AdminAccountService implements AdminAccountUseCase {

    private final IrctcAccountRepository accounts;
    private final UserDirectory users;

    /**
     * @param accounts IRCTC account port
     * @param users    user directory for the owner's name and phone
     */
    public AdminAccountService(IrctcAccountRepository accounts, UserDirectory users) {
        this.accounts = accounts;
        this.users = users;
    }

    @Override
    public IrctcAccountAdminListResponse list(Integer page, Integer pageSize, String status, String query) {
        int p = AdminPaging.page(page);
        int size = AdminPaging.size(pageSize, AdminConstants.DEFAULT_PAGE_SIZE);
        String statusFilter = "Active".equalsIgnoreCase(status) ? "ACTIVE" : "Deleted".equalsIgnoreCase(status) ? "DELETED" : null;

        PageResult<IrctcAccount> result = accounts.searchForAdmin(statusFilter, AdminPaging.search(query), p - 1, size);

        long all = 0;
        long active = 0;
        long deleted = 0;
        for (IrctcAccountStatusCountRow row : accounts.countByStatus()) {
            String s = row.status() != null ? row.status().toUpperCase(Locale.ROOT) : "";
            all += row.count();
            if ("ACTIVE".equals(s)) {
                active += row.count();
            } else if ("DELETED".equals(s)) {
                deleted += row.count();
            }
        }

        List<String> ids = result.content().stream().map(IrctcAccount::getUserId).filter(Objects::nonNull).distinct().toList();
        Map<String, UserSummary> owners = ids.isEmpty() ? Map.of() : users.findAll(ids);
        List<IrctcAccountAdminItem> items = result.content().stream().map(a -> toItem(a, OwnerLookup.of(owners, a.getUserId()))).toList();
        return new IrctcAccountAdminListResponse(items, result.totalElements(), p, size,
                new IrctcAccountAdminListResponse.StatusCounts(all, active, deleted));
    }

    private static IrctcAccountAdminItem toItem(IrctcAccount a, UserSummary owner) {
        return new IrctcAccountAdminItem(a.getId(), a.getUserId(), owner != null && owner.name() != null ? owner.name() : "",
                owner != null && owner.phone() != null ? owner.phone() : "", a.getIrctcUserLogin(),
                Boolean.TRUE.equals(a.getIsPrimary()), a.getStatus(),
                a.getCreatedAt() != null ? a.getCreatedAt().toString() : "",
                a.getUpdatedAt() != null ? a.getUpdatedAt().toString() : "");
    }
}
