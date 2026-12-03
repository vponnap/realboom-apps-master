package com.rider.admin.vehicle.repository.document;

import com.rider.admin.shared.enums.VehicleStatus;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.repository.DocumentBaseRepository;
import com.rider.admin.vehicle.model.Vehicle;
import com.rider.admin.vehicle.repository.VehicleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** DocumentStore-backed (Mongo or Postgres, per rider.admin.persistence.type) adapter for {@link VehicleRepository}. */
@Repository
public class DocumentVehicleRepository extends DocumentBaseRepository<Vehicle> implements VehicleRepository {

    public DocumentVehicleRepository(DocumentStore store) {
        super(store);
    }

    @Override
    protected Class<Vehicle> entityClass() {
        return Vehicle.class;
    }

    @Override
    public List<Vehicle> findWithAnyExpiryOnOrBefore(Instant threshold) {
        return find(DocQuery.all().anyOf(
                q -> q.lte("insuranceExpiry", threshold),
                q -> q.lte("fitnessExpiry", threshold),
                q -> q.lte("permitExpiry", threshold)));
    }

    @Override
    public Optional<Vehicle> findByVehicleNumber(String vehicleNumber) {
        return findOne(DocQuery.where("vehicleNumber", vehicleNumber));
    }

    @Override
    public Page<Vehicle> findAll(String search, VehicleStatus status, String vendorId, Pageable pageable) {
        DocQuery query = DocQuery.all();
        if (status != null) query.eq("status", status);
        if (vendorId != null) query.eq("vendorId", vendorId);
        if (search != null && !search.isBlank()) {
            query.containsIgnoreCase("vehicleNumber", search);
        }
        return findAll(query, pageable);
    }
}
