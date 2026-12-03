package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.Conversation;
import com.matrimonial.api.repository.ConversationRepository;
import com.matrimonial.api.repository.mapper.ConversationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoConversationRepositoryImpl implements ConversationRepository {

    private final SpringDataConversationMongoRepository springDataConversationMongoRepository;
    private final ConversationMapper conversationMapper;

    @Override
    public Conversation save(Conversation conversation) {
        var saved = springDataConversationMongoRepository.save(conversationMapper.toDocument(conversation));
        return conversationMapper.toDomain(saved);
    }

    @Override
    public Optional<Conversation> findById(String id) {
        return springDataConversationMongoRepository.findById(id).map(conversationMapper::toDomain);
    }

    @Override
    public Optional<Conversation> findByProfileAIdAndProfileBId(String profileAId, String profileBId) {
        return springDataConversationMongoRepository.findByProfileAIdAndProfileBId(profileAId, profileBId)
                .map(conversationMapper::toDomain);
    }

    @Override
    public List<Conversation> findByProfileAIdOrProfileBId(String profileAId, String profileBId) {
        return springDataConversationMongoRepository.findByProfileAIdOrProfileBId(profileAId, profileBId).stream()
                .map(conversationMapper::toDomain)
                .toList();
    }
}
