package com.rider.dispatchservice.driver.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "driver_fcm_tokens")
@IdClass(DriverFcmTokenId.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DriverFcmTokenEntity {

    @Id
    private String driverId;

    @Id
    private String fcmToken;
}
