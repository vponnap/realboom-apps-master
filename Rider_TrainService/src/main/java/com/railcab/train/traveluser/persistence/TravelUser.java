package com.railcab.train.traveluser.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;

/** A saved co-passenger profile owned by a user, used to prefill train bookings (table {@code travel_users}). */
@Entity
@Table(name = "travel_users")
@Getter
@Setter
public class TravelUser {

    /** Internal surrogate key. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization the record belongs to; null for records stored before organizations (V7 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** UAM user id of the owner. */
    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    @Column(name = "age", nullable = false)
    private Integer age;

    @Column(name = "gender", nullable = false, length = 20)
    private String gender;

    @Column(name = "nationality", nullable = false, length = 100)
    private String nationality = "India";

    @Column(name = "berth_preference", nullable = false, length = 50)
    private String berthPreference = "No Preference";

    @Column(name = "child_berth_flag", nullable = false)
    private Boolean childBerthFlag = false;

    @Column(name = "bedroll_choice", nullable = false)
    private Boolean bedrollChoice = false;

    /** IRCTC food code, a single character (V, N, D, ...). */
    @Column(name = "passenger_food_choice", nullable = false, length = 1)
    private String passengerFoodChoice = "D";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** UAM id of the actor that created the row. */
    @Column(name = "created_by", length = 64)
    private String createdBy;

    /** UAM id of the actor that last changed the row. */
    @Column(name = "updated_by", length = 64)
    private String updatedBy;
}
