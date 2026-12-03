package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.ContactReveal;
import com.matrimonial.api.repository.ContactRevealRepository;
import com.matrimonial.api.repository.mapper.ContactRevealMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoContactRevealRepositoryImpl implements ContactRevealRepository {

    private final SpringDataContactRevealMongoRepository springDataContactRevealMongoRepository;
    private final ContactRevealMapper contactRevealMapper;

    @Override
    public ContactReveal save(ContactReveal reveal) {
        var saved = springDataContactRevealMongoRepository.save(contactRevealMapper.toDocument(reveal));
        return contactRevealMapper.toDomain(saved);
    }

    @Override
    public long countByViewerProfileIdAndRevealedAtAfter(String viewerProfileId, java.time.Instant since) {
        return springDataContactRevealMongoRepository.countByViewerProfileIdAndRevealedAtAfter(viewerProfileId, since);
    }

    @Override
    public Optional<ContactReveal> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId) {
        return springDataContactRevealMongoRepository.findByViewerProfileIdAndViewedProfileId(viewerProfileId, viewedProfileId)
                .map(contactRevealMapper::toDomain);
    }
}
