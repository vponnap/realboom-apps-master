package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DismissedSuggestion;
import com.matrimonial.api.repository.DismissedSuggestionRepository;
import com.matrimonial.api.repository.mapper.DismissedSuggestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoDismissedSuggestionRepositoryImpl implements DismissedSuggestionRepository {

    private final SpringDataDismissedSuggestionMongoRepository springDataDismissedSuggestionMongoRepository;
    private final DismissedSuggestionMapper dismissedSuggestionMapper;

    @Override
    public DismissedSuggestion save(DismissedSuggestion dismissedSuggestion) {
        var saved = springDataDismissedSuggestionMongoRepository.save(
                dismissedSuggestionMapper.toDocument(dismissedSuggestion));
        return dismissedSuggestionMapper.toDomain(saved);
    }

    @Override
    public boolean existsByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId) {
        return springDataDismissedSuggestionMongoRepository
                .existsByProfileIdAndDismissedProfileId(profileId, dismissedProfileId);
    }

    @Override
    public List<DismissedSuggestion> findByProfileId(String profileId) {
        return springDataDismissedSuggestionMongoRepository.findByProfileId(profileId).stream()
                .map(dismissedSuggestionMapper::toDomain)
                .toList();
    }

    @Override
    public void deleteByProfileIdAndDismissedProfileId(String profileId, String dismissedProfileId) {
        springDataDismissedSuggestionMongoRepository
                .deleteByProfileIdAndDismissedProfileId(profileId, dismissedProfileId);
    }
}
