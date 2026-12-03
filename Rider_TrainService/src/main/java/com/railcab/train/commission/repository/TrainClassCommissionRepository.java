package com.railcab.train.commission.repository;

import com.railcab.train.security.TenantAccess;
import com.railcab.train.commission.persistence.TrainClassCommission;

import java.util.List;
import java.util.Optional;

/** Persistence port for {@link TrainClassCommission}. A duplicate class code raises a data-integrity violation. */
public interface TrainClassCommissionRepository {

    /**
     * Inserts or updates a commission row.
     *
     * @param commission the row
     * @return the saved row
     */
    TrainClassCommission save(TrainClassCommission commission);

    /**
     * Finds by surrogate id.
     *
     * @param id the id
     * @return the row, if any
     */
    Optional<TrainClassCommission> findById(Long id);

    /**
     * Tells whether a row with the id exists.
     *
     * @param id the id
     * @return true if present
     */
    boolean existsById(Long id);

    /**
     * Finds the commission configured for a class code (exact match).
     *
     * @param classCode the IRCTC class code
     * @return the row, if any
     */
    /** The rate of exactly this organization for the class ({@code tenantId} null = the shared rate). */
    Optional<TrainClassCommission> findExact(String classCode, String tenantId);

    /** The rate that applies to the caller: its organization's own rate first, otherwise the shared one (never another organization's). */
    default Optional<TrainClassCommission> findByClassCode(String classCode) {
        String tenantId = TenantAccess.stamp();
        if (tenantId != null) {
            Optional<TrainClassCommission> own = findExact(classCode, tenantId);
            if (own.isPresent()) {
                return own;
            }
        }
        return findExact(classCode, null);
    }

    /**
     * Tells whether a class code already has a commission row.
     *
     * @param classCode the IRCTC class code
     * @return true if present
     */
    /** True when the caller's own scope (its organization, or the shared set without one) already has a rate for the class. */
    boolean existsByClassCode(String classCode);

    /**
     * All commission rows ordered by class code.
     *
     * @return the rows
     */
    List<TrainClassCommission> findAllOrderByClassCode();

    /**
     * Deletes a row by id; a missing id is ignored.
     *
     * @param id the id
     */
    void deleteById(Long id);
}
