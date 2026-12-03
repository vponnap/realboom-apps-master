package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DismissedSuggestion;
import com.matrimonial.api.repository.DismissedSuggestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaDismissedSuggestionRepositoryImpl implements DismissedSuggestionRepository {

    private final SpringDataDismissedSuggestionJpaRepository springDataDismissedSuggestionJpaRepository;
    private final DismissedSuggestionEntityMapper dismissedSuggestionEntityMapper;

    @Override
    public DismissedSuggestion save(DismissedSuggestion dismissedSuggestion) {
        var saved = springDataDismissedSuggestionJpaRepository.save(
                dismissedSuggestionEntityMapper.toEntity(dismissedSuggestion));
        return dismissedSuggestionEntityMapper.toDomain(saved);
    }

    @Override
    public boolean existsByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId) {
        return springDataDismissedSuggestionJpaRepository
                .existsByProfileIdAndDismissedProfileId(profileId, dismissedProfileId);
    }

    @Override
    public List<DismissedSuggestion> findByProfileId(String profileId) {
        return springDataDismissedSuggestionJpaRepository.findByProfileId(profileId).stream()
                .map(dismissedSuggestionEntityMapper::toDomain)
                .toList();
    }

    /**
     * A derived delete needs its own transaction - Spring Data's default per-call
     * read-only transaction can't flush one.
     */
    @Override
    @Transactional
    public void deleteByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId) {
        springDataDismissedSuggestionJpaRepository
                .deleteByProfileIdAndDismissedProfileId(profileId, dismissedProfileId);
    }
}
