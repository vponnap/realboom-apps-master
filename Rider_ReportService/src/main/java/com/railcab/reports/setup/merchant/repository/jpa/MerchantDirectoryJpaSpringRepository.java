package com.railcab.reports.setup.merchant.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.railcab.reports.setup.merchant.persistence.jpa.MerchantDirectoryEntity;

public interface MerchantDirectoryJpaSpringRepository
        extends JpaRepository<MerchantDirectoryEntity, String>, JpaSpecificationExecutor<MerchantDirectoryEntity> {

    List<MerchantDirectoryEntity> findByProductName(String productName);

    Optional<MerchantDirectoryEntity> findByMerchantId(String merchantId);

    Optional<MerchantDirectoryEntity> findByMid(String mid);

    Optional<MerchantDirectoryEntity> findByProductNameAndMerchantId(String productName, String merchantId);

    Optional<MerchantDirectoryEntity> findByProductNameAndMid(String productName, String mid);

    List<MerchantDirectoryEntity> findByProductNameOrderByMidAsc(String productName, Pageable pageable);

    List<MerchantDirectoryEntity> findByProductNameAndMidGreaterThanOrderByMidAsc(String productName, String cursorMid,
            Pageable pageable);
}
