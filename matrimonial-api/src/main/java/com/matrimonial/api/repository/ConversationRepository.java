package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Conversation;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository {
    Conversation save(Conversation conversation);

    Optional<Conversation> findById(String id);

    Optional<Conversation> findByProfileAIdAndProfileBId(String profileAId, String profileBId);

    List<Conversation> findByProfileAIdOrProfileBId(String profileAId, String profileBId);
}
