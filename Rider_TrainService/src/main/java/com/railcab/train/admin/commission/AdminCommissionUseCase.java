package com.railcab.train.admin.commission;

import com.railcab.train.admin.commission.dto.CreateTrainClassCommissionRequest;
import com.railcab.train.admin.commission.dto.TrainClassCommissionItem;
import com.railcab.train.admin.commission.dto.UpdateTrainClassCommissionRequest;

import java.util.List;

/** Admin CRUD of the per-class platform commission rules. */
public interface AdminCommissionUseCase {

    /** @return all rules ordered by class code */
    List<TrainClassCommissionItem> list();

    /**
     * Creates a rule.
     *
     * @param request the rule
     * @param actor   admin user id, stamped in created_by and updated_by
     * @return the created rule
     * @throws com.railcab.train.common.TrainException 400 when the value exceeds the class cap, 409 when the class already has a rule
     */
    TrainClassCommissionItem create(CreateTrainClassCommissionRequest request, String actor);

    /**
     * Changes a rule.
     *
     * @param id      rule id
     * @param request the fields to change
     * @param actor   admin user id, stamped in updated_by
     * @throws com.railcab.train.common.TrainException 404 when unknown, 422 when the value exceeds the class cap
     */
    void update(Long id, UpdateTrainClassCommissionRequest request, String actor);

    /**
     * Deletes a rule.
     *
     * @param id rule id
     * @throws com.railcab.train.common.TrainException 404 when unknown
     */
    void delete(Long id);
}
