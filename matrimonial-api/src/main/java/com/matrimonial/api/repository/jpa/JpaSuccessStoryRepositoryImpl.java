package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.repository.SuccessStoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaSuccessStoryRepositoryImpl implements SuccessStoryRepository {

    private final SpringDataSuccessStoryJpaRepository springDataSuccessStoryJpaRepository;
    private final SuccessStoryEntityMapper successStoryEntityMapper;

    @Override
    public SuccessStory save(SuccessStory successStory) {
        var saved = springDataSuccessStoryJpaRepository.save(successStoryEntityMapper.toEntity(successStory));
        return successStoryEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<SuccessStory> findById(String id) {
        return springDataSuccessStoryJpaRepository.findById(id).map(successStoryEntityMapper::toDomain);
    }

    @Override
    public List<SuccessStory> findByStatus(DomainEnums.ReviewStatus status) {
        return springDataSuccessStoryJpaRepository.findByStatus(status).stream()
                .map(successStoryEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Page<SuccessStory> findByStatus(DomainEnums.ReviewStatus status, Pageable pageable) {
        return springDataSuccessStoryJpaRepository.findByStatus(status, pageable).map(successStoryEntityMapper::toDomain);
    }

    @Override
    public java.util.Optional<SuccessStory> findByProposalId(String proposalId) {
        return springDataSuccessStoryJpaRepository.findByProposalId(proposalId).map(successStoryEntityMapper::toDomain);
    }

    @Override
    public List<SuccessStory> findBySubmitterProfileId(String submitterProfileId) {
        return springDataSuccessStoryJpaRepository.findBySubmitterProfileId(submitterProfileId).stream()
                .map(successStoryEntityMapper::toDomain)
                .toList();
    }
}
