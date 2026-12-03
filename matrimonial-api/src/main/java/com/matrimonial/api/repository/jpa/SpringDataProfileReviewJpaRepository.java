package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataProfileReviewJpaRepository extends JpaRepository<ProfileReviewEntity, String> {
    List<ProfileReviewEntity> findByProfileIdOrderByCreatedAtDesc(String profileId);
}
