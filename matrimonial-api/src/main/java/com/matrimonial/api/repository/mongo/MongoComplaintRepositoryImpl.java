package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.*;
import com.matrimonial.api.repository.ComplaintRepository;
import com.matrimonial.api.repository.mapper.ComplaintMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoComplaintRepositoryImpl implements ComplaintRepository {

    private final SpringDataComplaintMongoRepository repository;
    private final ComplaintMapper mapper;

    @Override
    public Complaint save(Complaint complaint) {
        return mapper.toDomain(repository.save(mapper.toDocument(complaint)));
    }

    @Override
    public Optional<Complaint> findById(String id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<Complaint> findByCustomerUserId(String customerUserId, int limit) {
        return repository.findByCustomerUserId(customerUserId, PageRequest.of(0, limit, Sort.by("createdAt").descending())).stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<Complaint> findForStaff(String tenantId, Collection<String> franchiseIds, ComplaintStatus excludedStatus, int limit) {
        var page = PageRequest.of(0, limit, Sort.by("createdAt").descending());
        var found = franchiseIds == null || franchiseIds.isEmpty()
                ? repository.findByTenantIdAndStatusNot(tenantId, excludedStatus, page)
                : repository.findByTenantIdAndFranchiseIdInAndStatusNot(tenantId, franchiseIds, excludedStatus, page);
        return found.stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<Complaint> findFranchiseOverdue(java.time.Instant now, int limit) {
        return repository.findByStatusAndFranchiseDueAtBefore(ComplaintStatus.OPEN, now, PageRequest.of(0, limit, Sort.by("franchiseDueAt"))).stream().map(mapper::toDomain).toList();
    }
}
