package com.railcab.train.traveluser;

import com.railcab.train.traveluser.dto.CreateTravelUserRequest;
import com.railcab.train.traveluser.dto.PatchTravelUserRequest;
import com.railcab.train.traveluser.dto.TravelUserItem;

import java.util.List;

/** Saved passengers of the signed-in user. Every row is looked up by id AND owner; a mismatch is a 404. */
public interface TravelUserServiceUseCase {

    /**
     * Lists the caller's passengers, oldest first.
     *
     * @param input the caller
     * @return the passengers
     */
    ListOutput list(ListInput input);

    /**
     * Saves a passenger for the caller.
     *
     * @param input the caller and passenger
     * @return the saved passenger
     */
    ItemOutput create(CreateInput input);

    /**
     * Updates one of the caller's passengers.
     *
     * @param input the caller, id and changes
     * @return the updated passenger
     */
    ItemOutput patch(PatchInput input);

    /**
     * Deletes one of the caller's passengers.
     *
     * @param input the caller and id
     * @return the deleted id
     */
    DeleteOutput delete(DeleteInput input);

    /** Input of {@link #list}. @param userId the caller */
    record ListInput(String userId) {
    }

    /** Output of {@link #list}. @param items the passengers */
    record ListOutput(List<TravelUserItem> items) {
    }

    /** Input of {@link #create}. @param userId the caller @param request the passenger */
    record CreateInput(String userId, CreateTravelUserRequest request) {
    }

    /** Input of {@link #patch}. @param userId the caller @param id the passenger id @param request the changes */
    record PatchInput(String userId, Long id, PatchTravelUserRequest request) {
    }

    /** Output of create / patch. @param item the passenger */
    record ItemOutput(TravelUserItem item) {
    }

    /** Input of {@link #delete}. @param userId the caller @param id the passenger id */
    record DeleteInput(String userId, Long id) {
    }

    /** Output of {@link #delete}. @param id the deleted id */
    record DeleteOutput(Long id) {
    }
}
