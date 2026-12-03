package com.railcab.train.admin.traveluser;

import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.traveluser.dto.TravelUserAdminListResponse;
import com.railcab.train.common.PageResult;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.repository.TravelUserRepository;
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

class AdminTravelUserServiceTest {

    private TravelUserRepository repo;
    private UserDirectory users;
    private AdminTravelUserService service;

    @BeforeEach
    void setUp() {
        repo = mock(TravelUserRepository.class);
        users = mock(UserDirectory.class);
        service = new AdminTravelUserService(repo, users);
    }

    private static PageResult<TravelUser> page(List<TravelUser> rows) {
        return new PageResult<>(rows, 42, 3, 20, 0, rows.size(), true, false, rows.isEmpty());
    }

    private static TravelUser user(long id, String owner) {
        TravelUser t = new TravelUser();
        t.setId(id);
        t.setUserId(owner);
        t.setFullName("Name" + id);
        t.setAge(30);
        t.setGender("M");
        return t;
    }

    @Test
    void genderFilterAndPagingAreNormalised() {
        when(repo.searchForAdmin(any(), any(), anyInt(), anyInt())).thenReturn(page(List.of()));

        TravelUserAdminListResponse r = service.list(-3, 500, " all ", "  ");
        verify(repo).searchForAdmin(isNull(), isNull(), eq(0), eq(100));
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isEqualTo(42);
        assertThat(r.page()).isEqualTo(1);

        service.list(2, 10, " F ", " q ");
        verify(repo).searchForAdmin("F", "q", 1, 10);
        service.list(null, null, null, null);
        service.list(null, null, " ", null);
        verify(users, never()).findAll(anyCollection());
    }

    @Test
    void itemsCarryOwnerAndDefaults() {
        TravelUser a = user(1, "u1");
        a.setCreatedAt(OffsetDateTime.parse("2030-01-01T00:00:00Z"));
        a.setBedrollChoice(true);
        TravelUser b = user(2, "u2");
        b.setBedrollChoice(null);
        b.setChildBerthFlag(null);
        TravelUser c = user(3, null);
        when(repo.searchForAdmin(any(), any(), anyInt(), anyInt())).thenReturn(page(List.of(a, b, c)));
        when(users.findAll(anyCollection())).thenReturn(Map.of(
                "u1", new UserSummary("u1", "Asha", "999", null), "u2", new UserSummary("u2", null, null, null)));

        var items = service.list(1, 20, null, null).items();

        verify(users).findAll(List.of("u1", "u2"));
        assertThat(items.get(0).ownerName()).isEqualTo("Asha");
        assertThat(items.get(0).ownerPhone()).isEqualTo("999");
        assertThat(items.get(0).passengerBedrollChoice()).isTrue();
        assertThat(items.get(0).createdAt()).isNotEmpty();
        assertThat(items.get(0).updatedAt()).isEmpty();
        assertThat(items.get(1).ownerName()).isEmpty();
        assertThat(items.get(1).passengerBedrollChoice()).isFalse();
        assertThat(items.get(1).childBerthFlag()).isFalse();
        assertThat(items.get(2).ownerPhone()).isEmpty();
    }
}
