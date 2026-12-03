package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Conversation;
import com.matrimonial.api.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaConversationRepositoryImpl implements ConversationRepository {

    private final SpringDataConversationJpaRepository springDataConversationJpaRepository;
    private final ConversationEntityMapper conversationEntityMapper;

    @Override
    public Conversation save(Conversation conversation) {
        var saved = springDataConversationJpaRepository.save(conversationEntityMapper.toEntity(conversation));
        return conversationEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<Conversation> findById(String id) {
        return springDataConversationJpaRepository.findById(id).map(conversationEntityMapper::toDomain);
    }

    @Override
    public Optional<Conversation> findByProfileAIdAndProfileBId(String profileAId, String profileBId) {
        return springDataConversationJpaRepository.findByProfileAIdAndProfileBId(profileAId, profileBId)
                .map(conversationEntityMapper::toDomain);
    }

    @Override
    public List<Conversation> findByProfileAIdOrProfileBId(String profileAId, String profileBId) {
        return springDataConversationJpaRepository.findByProfileAIdOrProfileBId(profileAId, profileBId).stream()
                .map(conversationEntityMapper::toDomain)
                .toList();
    }
}
