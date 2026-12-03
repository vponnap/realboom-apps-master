package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.repository.document.FranchiseProposalDocument;
import com.matrimonial.api.repository.mapper.FranchiseProposalMapper;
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
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

/** Mongo adapter of the {@link FranchiseProposalRepository} port. */
@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoFranchiseProposalRepositoryImpl implements FranchiseProposalRepository {

    private final SpringDataFranchiseProposalMongoRepository repository;
    private final FranchiseProposalMapper mapper;
    private final MongoTemplate template;

    @Override
    public FranchiseProposal save(FranchiseProposal value) {
        return mapper.toDomain(repository.save(mapper.toDocument(value)));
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
        repository.findByTenantIdAndProfileAIdAndProfileBId(tenantId, profileId, otherProfileId).forEach(d -> both.add(mapper.toDomain(d)));
        repository.findByTenantIdAndProfileAIdAndProfileBId(tenantId, otherProfileId, profileId).forEach(d -> both.add(mapper.toDomain(d)));
        return both;
    }

    @Override
    public Page<FranchiseProposal> search(String tenantId, Collection<String> franchiseIds, String profileId, ProposalStage stage, Pageable pageable) {
        Criteria criteria = criteria(tenantId, franchiseIds, profileId, stage);
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        List<FranchiseProposal> rows = template.find(new Query(criteria).with(sorted), FranchiseProposalDocument.class).stream().map(mapper::toDomain).toList();
        return PageableExecutionUtils.getPage(rows, sorted, () -> template.count(new Query(criteria), FranchiseProposalDocument.class));
    }

    private static Criteria criteria(String tenantId, Collection<String> franchiseIds, String profileId, ProposalStage stage) {
        List<Criteria> all = new ArrayList<>();
        all.add(Criteria.where("tenantId").is(tenantId));
        if (franchiseIds != null && !franchiseIds.isEmpty()) {
            all.add(new Criteria().orOperator(Criteria.where("franchiseId").in(franchiseIds), Criteria.where("franchiseBId").in(franchiseIds)));
        }
        if (profileId != null) {
            all.add(new Criteria().orOperator(Criteria.where("profileAId").is(profileId), Criteria.where("profileBId").is(profileId)));
        }
        if (stage != null) {
            all.add(Criteria.where("stage").is(stage));
        }
        return new Criteria().andOperator(all.toArray(new Criteria[0]));
    }
}
