package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.Message;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.mapper.MessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoMessageRepositoryImpl implements MessageRepository {

    private final SpringDataMessageMongoRepository springDataMessageMongoRepository;
    private final MessageMapper messageMapper;

    @Override
    public Message save(Message message) {
        var saved = springDataMessageMongoRepository.save(messageMapper.toDocument(message));
        return messageMapper.toDomain(saved);
    }

    @Override
    public Optional<Message> findById(String id) {
        return springDataMessageMongoRepository.findById(id).map(messageMapper::toDomain);
    }

    @Override
    public List<Message> findByConversationIdOrderBySentAtAsc(String conversationId) {
        return springDataMessageMongoRepository.findByConversationIdOrderBySentAtAsc(conversationId).stream()
                .map(messageMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataMessageMongoRepository.count();
    }

    @Override
    public long countSentBetween(Instant from, Instant to) {
        return springDataMessageMongoRepository.countSentBetween(from, to);
    }

    @Override
    public Optional<Message> findByAttachmentFileRef(String attachmentFileRef) {
        return springDataMessageMongoRepository.findByAttachmentFileRef(attachmentFileRef).map(messageMapper::toDomain);
    }

    @Override
    public long countSentByProfileBetween(String senderProfileId, java.time.Instant from, java.time.Instant to) {
        return springDataMessageMongoRepository.countBySenderProfileIdAndSentAtGreaterThanEqualAndSentAtLessThan(senderProfileId, from, to);
    }
}
