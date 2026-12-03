package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.repository.mapper.SuccessStoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoSuccessStoryRepositoryImpl implements SuccessStoryRepository {

    private final SpringDataSuccessStoryMongoRepository springDataSuccessStoryMongoRepository;
    private final SuccessStoryMapper successStoryMapper;

    @Override
    public SuccessStory save(SuccessStory successStory) {
        var saved = springDataSuccessStoryMongoRepository.save(successStoryMapper.toDocument(successStory));
        return successStoryMapper.toDomain(saved);
    }

    @Override
    public Optional<SuccessStory> findById(String id) {
        return springDataSuccessStoryMongoRepository.findById(id).map(successStoryMapper::toDomain);
    }

    @Override
    public List<SuccessStory> findByStatus(DomainEnums.ReviewStatus status) {
        return springDataSuccessStoryMongoRepository.findByStatus(status).stream()
                .map(successStoryMapper::toDomain)
                .toList();
    }

    @Override
    public Page<SuccessStory> findByStatus(DomainEnums.ReviewStatus status, Pageable pageable) {
        return springDataSuccessStoryMongoRepository.findByStatus(status, pageable).map(successStoryMapper::toDomain);
    }

    @Override
    public java.util.Optional<SuccessStory> findByProposalId(String proposalId) {
        return springDataSuccessStoryMongoRepository.findByProposalId(proposalId).map(successStoryMapper::toDomain);
    }

    @Override
    public List<SuccessStory> findBySubmitterProfileId(String submitterProfileId) {
        return springDataSuccessStoryMongoRepository.findBySubmitterProfileId(submitterProfileId).stream()
                .map(successStoryMapper::toDomain)
                .toList();
    }
}
