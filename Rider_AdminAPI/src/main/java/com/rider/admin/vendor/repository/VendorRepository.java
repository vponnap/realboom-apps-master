package com.rider.admin.vendor.repository;

import com.rider.admin.shared.enums.VendorStatus;
import com.rider.admin.vendor.model.Vendor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

/**
 * Persistence port for vendors. Database-agnostic; see {@code mongo.MongoVendorRepository}
 * for the current backing implementation.
 */
public interface VendorRepository {

    Vendor save(Vendor vendor);

    Optional<Vendor> findById(String id);

    Vendor findByIdOrThrow(String id);

    Optional<Vendor> findByEmail(String email);

    Page<Vendor> findByStatus(VendorStatus status, Pageable pageable);

    Page<Vendor> findPendingApproval(Pageable pageable);

    Page<Vendor> findAll(Pageable pageable);
}
