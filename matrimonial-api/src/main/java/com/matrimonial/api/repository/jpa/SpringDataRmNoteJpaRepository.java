package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataRmNoteJpaRepository extends JpaRepository<RmNoteEntity, String> {
    List<RmNoteEntity> findByProfileIdOrderByCreatedAtDesc(String profileId);
}
