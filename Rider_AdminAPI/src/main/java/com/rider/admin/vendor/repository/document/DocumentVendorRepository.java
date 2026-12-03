package com.rider.admin.vendor.repository.document;

import com.rider.admin.shared.enums.VendorStatus;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.repository.DocumentBaseRepository;
import com.rider.admin.vendor.model.Vendor;
import com.rider.admin.vendor.repository.VendorRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** DocumentStore-backed (Mongo or Postgres, per rider.admin.persistence.type) adapter for {@link VendorRepository}. */
@Repository
public class DocumentVendorRepository extends DocumentBaseRepository<Vendor> implements VendorRepository {

    public DocumentVendorRepository(DocumentStore store) {
        super(store);
    }

    @Override
    protected Class<Vendor> entityClass() {
        return Vendor.class;
    }

    @Override
    public Optional<Vendor> findByEmail(String email) {
        return findOne(DocQuery.where("email", email));
    }

    @Override
    public Page<Vendor> findByStatus(VendorStatus status, Pageable pageable) {
        return findAll(DocQuery.where("status", status), pageable);
    }

    @Override
    public Page<Vendor> findPendingApproval(Pageable pageable) {
        return findByStatus(VendorStatus.PENDING_REVIEW, pageable);
    }

    @Override
    public Page<Vendor> findAll(Pageable pageable) {
        return findAll(DocQuery.all(), pageable);
    }
}
