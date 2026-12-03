package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.RmAssignment;
import com.matrimonial.api.repository.RmAssignmentRepository;
import com.matrimonial.api.repository.mapper.RmAssignmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoRmAssignmentRepositoryImpl implements RmAssignmentRepository {

    private final SpringDataRmAssignmentMongoRepository springDataRmAssignmentMongoRepository;
    private final RmAssignmentMapper rmAssignmentMapper;

    @Override
    public RmAssignment save(RmAssignment rmAssignment) {
        var saved = springDataRmAssignmentMongoRepository.save(rmAssignmentMapper.toDocument(rmAssignment));
        return rmAssignmentMapper.toDomain(saved);
    }

    @Override
    public Optional<RmAssignment> findByProfileId(String profileId) {
        return springDataRmAssignmentMongoRepository.findByProfileId(profileId).map(rmAssignmentMapper::toDomain);
    }

    @Override
    public List<RmAssignment> findByOpsUserId(String opsUserId) {
        return springDataRmAssignmentMongoRepository.findByOpsUserId(opsUserId).stream()
                .map(rmAssignmentMapper::toDomain)
                .toList();
    }
}
