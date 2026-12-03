package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.mapper.BlockMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoBlockRepositoryImpl implements BlockRepository {

    private final SpringDataBlockMongoRepository springDataBlockMongoRepository;
    private final BlockMapper blockMapper;

    @Override
    public Block save(Block block) {
        var saved = springDataBlockMongoRepository.save(blockMapper.toDocument(block));
        return blockMapper.toDomain(saved);
    }

    @Override
    public boolean existsByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId) {
        return springDataBlockMongoRepository.existsByBlockerProfileIdAndBlockedProfileId(blockerProfileId, blockedProfileId);
    }

    @Override
    public List<Block> findByBlockerProfileId(String blockerProfileId) {
        return springDataBlockMongoRepository.findByBlockerProfileId(blockerProfileId).stream()
                .map(blockMapper::toDomain)
                .toList();
    }

    @Override
    public List<Block> findByBlockerProfileIdOrBlockedProfileId(String profileId, String sameProfileId) {
        return springDataBlockMongoRepository.findByBlockerProfileIdOrBlockedProfileId(profileId, sameProfileId).stream()
                .map(blockMapper::toDomain)
                .toList();
    }

    @Override
    public void deleteByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId) {
        springDataBlockMongoRepository.deleteByBlockerProfileIdAndBlockedProfileId(blockerProfileId, blockedProfileId);
    }

    @Override
    public List<Block> findRecent(int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), size > 0 ? size : 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        return springDataBlockMongoRepository.findAll(pageable).stream()
                .map(blockMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataBlockMongoRepository.count();
    }
}
