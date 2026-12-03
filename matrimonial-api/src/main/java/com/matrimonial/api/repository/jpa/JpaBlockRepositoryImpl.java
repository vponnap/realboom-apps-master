package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.repository.BlockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaBlockRepositoryImpl implements BlockRepository {

    private final SpringDataBlockJpaRepository springDataBlockJpaRepository;
    private final BlockEntityMapper blockEntityMapper;

    @Override
    public Block save(Block block) {
        var saved = springDataBlockJpaRepository.save(blockEntityMapper.toEntity(block));
        return blockEntityMapper.toDomain(saved);
    }

    @Override
    public boolean existsByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId) {
        return springDataBlockJpaRepository.existsByBlockerProfileIdAndBlockedProfileId(blockerProfileId, blockedProfileId);
    }

    @Override
    public List<Block> findByBlockerProfileId(String blockerProfileId) {
        return springDataBlockJpaRepository.findByBlockerProfileId(blockerProfileId).stream()
                .map(blockEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Block> findByBlockerProfileIdOrBlockedProfileId(String profileId, String sameProfileId) {
        return springDataBlockJpaRepository.findByBlockerProfileIdOrBlockedProfileId(profileId, sameProfileId).stream()
                .map(blockEntityMapper::toDomain)
                .toList();
    }

    @Override
    public void deleteByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId) {
        springDataBlockJpaRepository.deleteByBlockerProfileIdAndBlockedProfileId(blockerProfileId, blockedProfileId);
    }

    @Override
    public List<Block> findRecent(int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), size > 0 ? size : 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        return springDataBlockJpaRepository.findAll(pageable).stream()
                .map(blockEntityMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataBlockJpaRepository.count();
    }
}
