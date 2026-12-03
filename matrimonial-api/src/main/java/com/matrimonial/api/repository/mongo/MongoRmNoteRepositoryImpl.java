package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.RmNote;
import com.matrimonial.api.repository.RmNoteRepository;
import com.matrimonial.api.repository.mapper.RmNoteMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoRmNoteRepositoryImpl implements RmNoteRepository {

    private final SpringDataRmNoteMongoRepository springDataRmNoteMongoRepository;
    private final RmNoteMapper rmNoteMapper;

    @Override
    public RmNote save(RmNote rmNote) {
        var saved = springDataRmNoteMongoRepository.save(rmNoteMapper.toDocument(rmNote));
        return rmNoteMapper.toDomain(saved);
    }

    @Override
    public List<RmNote> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataRmNoteMongoRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(rmNoteMapper::toDomain)
                .toList();
    }
}
