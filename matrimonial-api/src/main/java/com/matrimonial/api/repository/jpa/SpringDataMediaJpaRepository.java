package com.matrimonial.api.repository.jpa;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataMediaJpaRepository extends JpaRepository<MediaEntity, String> {
    List<MediaEntity> findByVerifiedFalse();
    Page<MediaEntity> findByVerifiedFalse(Pageable pageable);

    Page<MediaEntity> findByDmsDocumentIdIsNull(Pageable pageable);
}
