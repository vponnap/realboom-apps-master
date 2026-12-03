package com.railcab.train.admin.traveluser;

import com.railcab.train.admin.traveluser.dto.TravelUserAdminListResponse;

/** Admin read view of saved passengers. */
public interface AdminTravelUserUseCase {

    /**
     * @param page     one-based page, default 1
     * @param pageSize page size, default 20, max 100
     * @param gender   All, Male, Female or Other
     * @param query    text matched against the passenger name and the owner's user id
     * @return one page
     */
    TravelUserAdminListResponse list(Integer page, Integer pageSize, String gender, String query);
}
