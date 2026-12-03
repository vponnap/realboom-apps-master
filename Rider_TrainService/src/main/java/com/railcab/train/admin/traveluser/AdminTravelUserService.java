package com.railcab.train.admin.traveluser;

import com.railcab.train.admin.AdminConstants;
import com.railcab.train.admin.AdminPaging;
import com.railcab.train.admin.OwnerLookup;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.traveluser.dto.TravelUserAdminItem;
import com.railcab.train.admin.traveluser.dto.TravelUserAdminListResponse;
import com.railcab.train.common.PageResult;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.repository.TravelUserRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Admin read view of saved passengers. */
@Service
public class AdminTravelUserService implements AdminTravelUserUseCase {

    private final TravelUserRepository travelUsers;
    private final UserDirectory users;

    /**
     * @param travelUsers saved passenger port
     * @param users       user directory for the owner's name and phone
     */
    public AdminTravelUserService(TravelUserRepository travelUsers, UserDirectory users) {
        this.travelUsers = travelUsers;
        this.users = users;
    }

    @Override
    public TravelUserAdminListResponse list(Integer page, Integer pageSize, String gender, String query) {
        int p = AdminPaging.page(page);
        int size = AdminPaging.size(pageSize, AdminConstants.DEFAULT_PAGE_SIZE);
        String genderFilter = gender == null || gender.isBlank() || "All".equalsIgnoreCase(gender.trim()) ? null : gender.trim();

        PageResult<TravelUser> result = travelUsers.searchForAdmin(genderFilter, AdminPaging.search(query), p - 1, size);
        List<String> ids = result.content().stream().map(TravelUser::getUserId).filter(Objects::nonNull).distinct().toList();
        Map<String, UserSummary> owners = ids.isEmpty() ? Map.of() : users.findAll(ids);
        List<TravelUserAdminItem> items = result.content().stream().map(t -> toItem(t, OwnerLookup.of(owners, t.getUserId()))).toList();
        return new TravelUserAdminListResponse(items, result.totalElements(), p, size);
    }

    private static TravelUserAdminItem toItem(TravelUser t, UserSummary owner) {
        return new TravelUserAdminItem(t.getId(), t.getUserId(), owner != null && owner.name() != null ? owner.name() : "",
                owner != null && owner.phone() != null ? owner.phone() : "", t.getFullName(), t.getAge(), t.getGender(),
                t.getBerthPreference(), t.getNationality(), t.getPassengerFoodChoice(),
                Boolean.TRUE.equals(t.getBedrollChoice()), Boolean.TRUE.equals(t.getChildBerthFlag()),
                t.getCreatedAt() != null ? t.getCreatedAt().toString() : "",
                t.getUpdatedAt() != null ? t.getUpdatedAt().toString() : "");
    }
}
