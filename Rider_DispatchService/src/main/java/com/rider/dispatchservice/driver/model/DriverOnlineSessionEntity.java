package com.rider.dispatchservice.driver.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** One stretch of time a driver was online. {@code endedAt} is null while the driver is still online. */
@Entity
@Table(name = "driver_online_session")
@Getter
@Setter
@NoArgsConstructor
public class DriverOnlineSessionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "driver_id", nullable = false)
    private String driverId;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    public DriverOnlineSessionEntity(String driverId, LocalDateTime startedAt) {
        this.driverId = driverId;
        this.startedAt = startedAt;
    }
}
