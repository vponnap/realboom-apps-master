package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** JPA adapter of the {@link FranchiseProposalRepository} port (MySQL and PostgreSQL). */
@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaFranchiseProposalRepositoryImpl implements FranchiseProposalRepository {

    private final SpringDataFranchiseProposalJpaRepository repository;
    private final FranchiseProposalEntityMapper mapper;

    @Override
    public FranchiseProposal save(FranchiseProposal value) {
        return mapper.toDomain(repository.save(mapper.toEntity(value)));
    }

    @Override
    public List<FranchiseProposal> findByCommissionStatus(com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus status, int limit) {
        return repository.findByCommissionStatus(status, PageRequest.of(0, limit, Sort.by("updatedAt"))).stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<FranchiseProposal> findCreatedSince(String tenantId, java.util.Collection<String> franchiseIds, java.time.Instant since, int limit) {
        var page = PageRequest.of(0, limit, Sort.by("createdAt").descending());
        if (franchiseIds == null || franchiseIds.isEmpty()) {
            return repository.findByTenantIdAndCreatedAtGreaterThanEqual(tenantId, since, page).stream().map(mapper::toDomain).toList();
        }
        java.util.Map<String, FranchiseProposal> byId = new java.util.LinkedHashMap<>();
        repository.findByTenantIdAndFranchiseIdInAndCreatedAtGreaterThanEqual(tenantId, franchiseIds, since, page)
                .forEach(d -> byId.putIfAbsent(d.getId(), mapper.toDomain(d)));
        repository.findByTenantIdAndFranchiseBIdInAndCreatedAtGreaterThanEqual(tenantId, franchiseIds, since, page)
                .forEach(d -> byId.putIfAbsent(d.getId(), mapper.toDomain(d)));
        return List.copyOf(byId.values());
    }

    @Override
    public List<FranchiseProposal> findInvolving(String tenantId, java.util.Collection<String> profileIds, int limit) {
        if (profileIds == null || profileIds.isEmpty()) {
            return List.of();
        }
        var page = PageRequest.of(0, limit, Sort.by("createdAt").descending());
        java.util.Map<String, FranchiseProposal> byId = new java.util.LinkedHashMap<>();
        repository.findByTenantIdAndProfileAIdIn(tenantId, profileIds, page).forEach(d -> byId.putIfAbsent(d.getId(), mapper.toDomain(d)));
        repository.findByTenantIdAndProfileBIdIn(tenantId, profileIds, page).forEach(d -> byId.putIfAbsent(d.getId(), mapper.toDomain(d)));
        return List.copyOf(byId.values());
    }

    @Override
    public List<FranchiseProposal> findMeetingsDue(java.time.Instant from, java.time.Instant to, int limit) {
        return repository.findByStageAndMeetingAtBetweenAndMeetingReminderSentAtIsNull(
                com.matrimonial.api.domain.franchise.ProposalStage.MEETING_SET, from, to, PageRequest.of(0, limit, Sort.by("meetingAt")))
                .stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<FranchiseProposal> findFirstResponseOverdue(java.time.Instant now, int limit) {
        return repository.findByStageAndFirstResponseDueAtBeforeAndSlaBreachNotifiedAtIsNull(
                com.matrimonial.api.domain.franchise.ProposalStage.REQUESTED, now, PageRequest.of(0, limit, Sort.by("firstResponseDueAt")))
                .stream().map(mapper::toDomain).toList();
    }

    @Override
    public Optional<FranchiseProposal> findByIdAndTenantId(String id, String tenantId) {
        return repository.findByIdAndTenantId(id, tenantId).map(mapper::toDomain);
    }

    @Override
    public List<FranchiseProposal> findBetween(String tenantId, String profileId, String otherProfileId) {
        List<FranchiseProposal> both = new ArrayList<>();
        repository.findByTenantIdAndProfileAIdAndProfileBId(tenantId, profileId, otherProfileId).forEach(e -> both.add(mapper.toDomain(e)));
        repository.findByTenantIdAndProfileAIdAndProfileBId(tenantId, otherProfileId, profileId).forEach(e -> both.add(mapper.toDomain(e)));
        return both;
    }

    @Override
    public Page<FranchiseProposal> search(String tenantId, Collection<String> franchiseIds, String profileId, ProposalStage stage, Pageable pageable) {
        Specification<FranchiseProposalEntity> spec = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.equal(root.get("tenantId"), tenantId));
            if (franchiseIds != null && !franchiseIds.isEmpty()) {
                all.add(cb.or(root.get("franchiseId").in(franchiseIds), root.get("franchiseBId").in(franchiseIds)));
            }
            if (profileId != null) {
                all.add(cb.or(cb.equal(root.get("profileAId"), profileId), cb.equal(root.get("profileBId"), profileId)));
            }
            if (stage != null) {
                all.add(cb.equal(root.get("stage"), stage));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        return repository.findAll(spec, sorted).map(mapper::toDomain);
    }
}
