package com.rider.admin.vehicle.repository;

import com.rider.admin.shared.enums.VehicleStatus;
import com.rider.admin.vehicle.model.Vehicle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for vehicles. Database-agnostic; see {@code mongo.MongoVehicleRepository}
 * for the current backing implementation.
 */
public interface VehicleRepository {

    Vehicle save(Vehicle vehicle);

    Vehicle findByIdOrThrow(String id);

    List<Vehicle> findAll();

    /** Vehicles whose insurance, fitness or permit expiry is on or before {@code threshold} (already expired included). */
    List<Vehicle> findWithAnyExpiryOnOrBefore(Instant threshold);

    Optional<Vehicle> findByVehicleNumber(String vehicleNumber);

    Page<Vehicle> findAll(String search, VehicleStatus status, String vendorId, Pageable pageable);
}
