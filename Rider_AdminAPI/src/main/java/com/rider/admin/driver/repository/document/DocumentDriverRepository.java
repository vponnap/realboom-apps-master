package com.rider.admin.driver.repository.document;

import com.rider.admin.driver.model.Driver;
import com.rider.admin.driver.repository.DriverRepository;
import com.rider.admin.shared.enums.DriverStatus;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.repository.DocumentBaseRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** DocumentStore-backed (Mongo or Postgres, per rider.admin.persistence.type) adapter for {@link DriverRepository}. */
@Repository
public class DocumentDriverRepository extends DocumentBaseRepository<Driver> implements DriverRepository {

    private static final List<DriverStatus> PENDING_STATUSES = List.of(
            DriverStatus.DOCS_UPLOADED, DriverStatus.UNDER_REVIEW);

    public DocumentDriverRepository(DocumentStore store) {
        super(store);
    }

    @Override
    protected Class<Driver> entityClass() {
        return Driver.class;
    }

    @Override
    public Optional<Driver> findByPhoneNumber(String phoneNumber) {
        return findOne(DocQuery.where("phoneNumber", phoneNumber));
    }

    @Override
    public Page<Driver> findPendingDrivers(String vendorId, Pageable pageable) {
        DocQuery query = DocQuery.all().in("status", PENDING_STATUSES);
        if (vendorId != null && !vendorId.isBlank()) {
            query.eq("vendorId", vendorId);
        }
        return findAll(query, pageable);
    }

    @Override
    public Page<Driver> findAll(String search, DriverStatus status, String vendorId, Pageable pageable) {
        DocQuery query = DocQuery.all();
        if (status != null) {
            query.eq("status", status);
        }
        if (vendorId != null && !vendorId.isBlank()) {
            query.eq("vendorId", vendorId);
        }
        if (search != null && !search.isBlank()) {
            String term = search.trim();
            query.anyOf(
                    q -> q.containsIgnoreCase("fullName", term),
                    q -> q.containsIgnoreCase("phoneNumber", term));
        }
        return findAll(query, pageable);
    }
}
