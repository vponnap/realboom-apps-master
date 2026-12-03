package com.railcab.train.traveluser.repository;

import com.railcab.train.common.PageResult;
import com.railcab.train.traveluser.persistence.TravelUser;

import java.util.List;
import java.util.Optional;

/** Persistence port for {@link TravelUser} (saved co-passengers). */
public interface TravelUserRepository {

    /**
     * Inserts or updates a travel user.
     *
     * @param travelUser the travel user
     * @return the saved travel user
     */
    TravelUser save(TravelUser travelUser);

    /**
     * Finds by surrogate id.
     *
     * @param id the id
     * @return the travel user, if any
     */
    Optional<TravelUser> findById(Long id);

    /**
     * Finds a travel user only if it belongs to the given owner.
     *
     * @param id     the id
     * @param userId the owner's UAM user id
     * @return the travel user, if any
     */
    Optional<TravelUser> findByIdAndUserId(Long id, String userId);

    /**
     * An owner's travel users, oldest first.
     *
     * @param userId the owner's UAM user id
     * @return the travel users
     */
    List<TravelUser> findByUserId(String userId);

    /**
     * Number of travel users an owner has saved.
     *
     * @param userId the owner's UAM user id
     * @return the count
     */
    long countByUserId(String userId);

    /**
     * Deletes by id; a missing id is ignored.
     *
     * @param id the id
     */
    void deleteById(Long id);

    /**
     * Admin list, newest first.
     *
     * @param gender optional bucket: {@code Male} (matches Male or M), {@code Female} (Female or F),
     *               {@code Other} (Other); null, blank or anything else (e.g. All) = no filter
     * @param search optional text matched against passenger name and owner user id
     * @param page   zero-based page
     * @param size   page size
     * @return the page
     */
    PageResult<TravelUser> searchForAdmin(String gender, String search, int page, int size);
}
