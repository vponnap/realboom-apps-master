package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.SuccessStory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface SuccessStoryRepository {
    SuccessStory save(SuccessStory successStory);

    Optional<SuccessStory> findById(String id);

    List<SuccessStory> findByStatus(DomainEnums.ReviewStatus status);

    Page<SuccessStory> findByStatus(DomainEnums.ReviewStatus status, Pageable pageable);

    List<SuccessStory> findBySubmitterProfileId(String submitterProfileId);

    /** The story made from this confirmed proposal, if any (one per proposal). */
    Optional<SuccessStory> findByProposalId(String proposalId);
}
