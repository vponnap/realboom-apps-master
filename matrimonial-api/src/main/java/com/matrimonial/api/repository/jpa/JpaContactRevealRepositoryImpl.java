package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ContactReveal;
import com.matrimonial.api.repository.ContactRevealRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaContactRevealRepositoryImpl implements ContactRevealRepository {

    private final SpringDataContactRevealJpaRepository springDataContactRevealJpaRepository;
    private final ContactRevealEntityMapper contactRevealEntityMapper;

    @Override
    public ContactReveal save(ContactReveal reveal) {
        var saved = springDataContactRevealJpaRepository.save(contactRevealEntityMapper.toEntity(reveal));
        return contactRevealEntityMapper.toDomain(saved);
    }

    @Override
    public long countByViewerProfileIdAndRevealedAtAfter(String viewerProfileId, java.time.Instant since) {
        return springDataContactRevealJpaRepository.countByViewerProfileIdAndRevealedAtAfter(viewerProfileId, since);
    }

    @Override
    public Optional<ContactReveal> findByViewerProfileIdAndViewedProfileId(String viewerProfileId, String viewedProfileId) {
        return springDataContactRevealJpaRepository.findByViewerProfileIdAndViewedProfileId(viewerProfileId, viewedProfileId)
                .map(contactRevealEntityMapper::toDomain);
    }
}
