package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.RmAssignment;
import com.matrimonial.api.repository.RmAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaRmAssignmentRepositoryImpl implements RmAssignmentRepository {

    private final SpringDataRmAssignmentJpaRepository springDataRmAssignmentJpaRepository;
    private final RmAssignmentEntityMapper rmAssignmentEntityMapper;

    @Override
    public RmAssignment save(RmAssignment rmAssignment) {
        var saved = springDataRmAssignmentJpaRepository.save(rmAssignmentEntityMapper.toEntity(rmAssignment));
        return rmAssignmentEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<RmAssignment> findByProfileId(String profileId) {
        return springDataRmAssignmentJpaRepository.findByProfileId(profileId).map(rmAssignmentEntityMapper::toDomain);
    }

    @Override
    public List<RmAssignment> findByOpsUserId(String opsUserId) {
        return springDataRmAssignmentJpaRepository.findByOpsUserId(opsUserId).stream()
                .map(rmAssignmentEntityMapper::toDomain)
                .toList();
    }
}
