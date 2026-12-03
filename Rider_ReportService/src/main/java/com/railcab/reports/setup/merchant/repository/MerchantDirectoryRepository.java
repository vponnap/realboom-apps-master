package com.railcab.reports.setup.merchant.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;

/**
 * Store-agnostic port for {@link MerchantDirectoryEntry} persistence. Implemented by
 * {@code MerchantDirectoryMongoRepositoryAdapter} (default) or
 * {@code MerchantDirectoryJpaRepositoryAdapter}, selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 */
public interface MerchantDirectoryRepository {

    MerchantDirectoryEntry save(MerchantDirectoryEntry entry);

    MerchantDirectoryEntry update(MerchantDirectoryEntry entry);

    List<String> findAllMids();

    List<String> findAllMidsByProductName(String productName);

    Optional<MerchantDirectoryEntry> findByIdentity(String id, String productName);

    List<MerchantDirectoryEntry> search(MerchantDirectorySearchFilter filter, int page, int size);

    Optional<MerchantDirectoryEntry> findByProductNameAndMid(String productName, String mid);

    List<MerchantDirectoryEntry> findPageByProductNameAfterMid(String productName, String cursorMid, int pageSize);
}
