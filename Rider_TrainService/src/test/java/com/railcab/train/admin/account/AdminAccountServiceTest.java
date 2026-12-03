package com.railcab.train.admin.account;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.account.repository.IrctcAccountStatusCountRow;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.account.dto.IrctcAccountAdminListResponse;
import com.railcab.train.common.PageResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAccountServiceTest {

    private IrctcAccountRepository accounts;
    private UserDirectory users;
    private AdminAccountService service;

    @BeforeEach
    void setUp() {
        accounts = mock(IrctcAccountRepository.class);
        users = mock(UserDirectory.class);
        service = new AdminAccountService(accounts, users);
        when(accounts.countByStatus()).thenReturn(List.of());
    }

    private static PageResult<IrctcAccount> page(List<IrctcAccount> rows) {
        return new PageResult<>(rows, rows.size(), 1, 20, 0, rows.size(), true, true, rows.isEmpty());
    }

    private static IrctcAccount account(long id, String userId, boolean primary, String status) {
        IrctcAccount a = new IrctcAccount();
        a.setId(id);
        a.setUserId(userId);
        a.setIrctcUserLogin("login" + id);
        a.setIsPrimary(primary);
        a.setStatus(status);
        return a;
    }

    @Test
    void emptyListSkipsUserLookupAndNormalisesPaging() {
        when(accounts.searchForAdmin(any(), any(), anyInt(), anyInt())).thenReturn(page(List.of()));
        IrctcAccountAdminListResponse r = service.list(0, 1000, null, "  ");
        assertThat(r.items()).isEmpty();
        assertThat(r.page()).isEqualTo(1);
        assertThat(r.pageSize()).isEqualTo(100);
        verify(accounts).searchForAdmin(isNull(), isNull(), eq(0), eq(100));
        verify(users, never()).findAll(anyCollection());
    }

    @Test
    void statusFilterIsMappedCaseInsensitively() {
        when(accounts.searchForAdmin(any(), any(), anyInt(), anyInt())).thenReturn(page(List.of()));
        service.list(2, 10, "active", " abc ");
        verify(accounts).searchForAdmin("ACTIVE", "abc", 1, 10);
        service.list(null, null, "DELETED", null);
        verify(accounts).searchForAdmin(eq("DELETED"), isNull(), eq(0), anyInt());
        service.list(null, null, "other", null);
        verify(accounts).searchForAdmin(isNull(), isNull(), eq(0), anyInt());
    }

    @Test
    void itemsCarryOwnerDetailsAndCountsAreTallied() {
        IrctcAccount a1 = account(1, "u1", true, "ACTIVE");
        a1.setCreatedAt(OffsetDateTime.parse("2030-01-01T00:00:00Z"));
        IrctcAccount a2 = account(2, "u2", false, "DELETED");
        IrctcAccount a3 = account(3, null, false, "ACTIVE");
        a3.setIsPrimary(null);
        when(accounts.searchForAdmin(any(), any(), anyInt(), anyInt())).thenReturn(page(List.of(a1, a2, a3)));
        when(accounts.countByStatus()).thenReturn(List.of(
                new IrctcAccountStatusCountRow("active", 5), new IrctcAccountStatusCountRow("DELETED", 2),
                new IrctcAccountStatusCountRow(null, 1), new IrctcAccountStatusCountRow("OTHER", 1)));
        when(users.findAll(anyCollection())).thenReturn(Map.of(
                "u1", new UserSummary("u1", "Asha", "999", null), "u2", new UserSummary("u2", null, null, null)));

        IrctcAccountAdminListResponse r = service.list(null, null, null, null);

        assertThat(r.total()).isEqualTo(3);
        assertThat(r.statusCounts().All()).isEqualTo(9);
        assertThat(r.statusCounts().Active()).isEqualTo(5);
        assertThat(r.statusCounts().Deleted()).isEqualTo(2);
        verify(users).findAll(List.of("u1", "u2"));
        assertThat(r.items().get(0).userName()).isEqualTo("Asha");
        assertThat(r.items().get(0).userPhone()).isEqualTo("999");
        assertThat(r.items().get(0).isPrimary()).isTrue();
        assertThat(r.items().get(0).createdAt()).isNotEmpty();
        assertThat(r.items().get(0).updatedAt()).isEmpty();
        assertThat(r.items().get(1).userName()).isEmpty();
        assertThat(r.items().get(2).userPhone()).isEmpty();
        assertThat(r.items().get(2).isPrimary()).isFalse();
    }
}
