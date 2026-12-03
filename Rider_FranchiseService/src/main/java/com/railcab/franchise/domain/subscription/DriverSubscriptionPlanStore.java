package com.railcab.franchise.domain.subscription;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Port: the subscription plans of each organization. Every call names the organization and sees only its plans. */
public interface DriverSubscriptionPlanStore {

    void insert(DriverSubscriptionPlan plan, String actorUserId, Instant at);

    /** Stores the change when the stored version is {@code expectedVersion} (and adds one to it); false when it was not. */
    boolean update(DriverSubscriptionPlan plan, long expectedVersion, String actorUserId, Instant at);

    Optional<DriverSubscriptionPlan> find(String tenantId, String planId);

    /** The organization's plans with these ids (one query; ids of other organizations are not found). */
    List<DriverSubscriptionPlan> findAll(String tenantId, java.util.Collection<String> planIds);

    /**
     * The organization's plans, newest first.
     *
     * @param franchiseId only this franchise's plans (null: all of them)
     * @param includeInactive also the switched-off ones
     */
    List<DriverSubscriptionPlan> list(String tenantId, String franchiseId, boolean includeInactive);

    /** The organization's plans (every scope) in force on {@code day}. */
    List<DriverSubscriptionPlan> inForce(String tenantId, LocalDate day);
}
