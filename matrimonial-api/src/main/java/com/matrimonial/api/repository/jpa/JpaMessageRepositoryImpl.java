package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Message;
import com.matrimonial.api.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaMessageRepositoryImpl implements MessageRepository {

    private final SpringDataMessageJpaRepository springDataMessageJpaRepository;
    private final MessageEntityMapper messageEntityMapper;

    @Override
    public Message save(Message message) {
        var saved = springDataMessageJpaRepository.save(messageEntityMapper.toEntity(message));
        return messageEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<Message> findById(String id) {
        return springDataMessageJpaRepository.findById(id).map(messageEntityMapper::toDomain);
    }

    @Override
    public List<Message> findByConversationIdOrderBySentAtAsc(String conversationId) {
        return springDataMessageJpaRepository.findByConversationIdOrderBySentAtAsc(conversationId).stream()
                .map(messageEntityMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataMessageJpaRepository.count();
    }

    @Override
    public long countSentBetween(Instant from, Instant to) {
        return springDataMessageJpaRepository.countBySentAtGreaterThanEqualAndSentAtLessThan(from, to);
    }

    @Override
    public Optional<Message> findByAttachmentFileRef(String attachmentFileRef) {
        return springDataMessageJpaRepository.findByAttachmentFileRef(attachmentFileRef).map(messageEntityMapper::toDomain);
    }

    @Override
    public long countSentByProfileBetween(String senderProfileId, java.time.Instant from, java.time.Instant to) {
        return springDataMessageJpaRepository.countBySenderProfileIdAndSentAtGreaterThanEqualAndSentAtLessThan(senderProfileId, from, to);
    }
}
