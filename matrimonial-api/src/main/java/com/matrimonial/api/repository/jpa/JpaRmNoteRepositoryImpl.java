package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.RmNote;
import com.matrimonial.api.repository.RmNoteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaRmNoteRepositoryImpl implements RmNoteRepository {

    private final SpringDataRmNoteJpaRepository springDataRmNoteJpaRepository;
    private final RmNoteEntityMapper rmNoteEntityMapper;

    @Override
    public RmNote save(RmNote rmNote) {
        var saved = springDataRmNoteJpaRepository.save(rmNoteEntityMapper.toEntity(rmNote));
        return rmNoteEntityMapper.toDomain(saved);
    }

    @Override
    public List<RmNote> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataRmNoteJpaRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(rmNoteEntityMapper::toDomain)
                .toList();
    }
}
