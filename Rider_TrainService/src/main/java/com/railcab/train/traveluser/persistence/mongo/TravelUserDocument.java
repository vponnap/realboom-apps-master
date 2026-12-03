package com.railcab.train.traveluser.persistence.mongo;

import org.springframework.data.mongodb.core.index.Indexed;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;

/** MongoDB representation of a {@code TravelUser} (collection {@code travel_users}). */
@Document(collection = "travel_users")
@CompoundIndex(name = "idx_travel_users_user", def = "{'user_id': 1, 'created_at': 1, '_id': 1}")
@Getter
@Setter
public class TravelUserDocument {

    /** Surrogate key from the {@code travel_users} sequence. */
    @Id
    private Long id;

    /** Organization the record belongs to; absent for records stored before organizations. */
    @Indexed(name = "idx_travel_users_tenant")
    @Field("tenant_id")
    private String tenantId;

    @Field("user_id")
    private String userId;

    @Field("full_name")
    private String fullName;

    @Field("age")
    private Integer age;

    @Field("gender")
    private String gender;

    @Field("nationality")
    private String nationality;

    @Field("berth_preference")
    private String berthPreference;

    @Field("child_berth_flag")
    private Boolean childBerthFlag;

    @Field("bedroll_choice")
    private Boolean bedrollChoice;

    @Field("passenger_food_choice")
    private String passengerFoodChoice;

    @Field("created_at")
    private Instant createdAt;

    @Field("updated_at")
    private Instant updatedAt;

    @Field("created_by")
    private String createdBy;

    @Field("updated_by")
    private String updatedBy;
}
