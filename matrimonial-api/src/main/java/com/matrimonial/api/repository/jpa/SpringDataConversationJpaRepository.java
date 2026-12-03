package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataConversationJpaRepository extends JpaRepository<ConversationEntity, String> {
    Optional<ConversationEntity> findByProfileAIdAndProfileBId(String profileAId, String profileBId);

    List<ConversationEntity> findByProfileAIdOrProfileBId(String profileAId, String profileBId);
}
