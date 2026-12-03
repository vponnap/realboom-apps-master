package com.railcab.reports.setup.systemconfig.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.systemconfig.model.TempStorage;
import com.railcab.reports.setup.systemconfig.persistence.jpa.TempStorageEntity;
import com.railcab.reports.setup.systemconfig.repository.TempStorageRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class TempStorageJpaRepositoryAdapter implements TempStorageRepository {

    private final TempStorageJpaSpringRepository springRepository;

    public TempStorageJpaRepositoryAdapter(TempStorageJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public TempStorage save(TempStorage tempStorage) {
        return toDomain(springRepository.save(toEntity(tempStorage)));
    }

    @Override
    public Optional<TempStorage> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private TempStorage toDomain(TempStorageEntity entity) {
        TempStorage tempStorage = new TempStorage();
        tempStorage.setId(entity.getId());
        tempStorage.setKvObj(entity.getKvObj());
        tempStorage.setDataTimeStampOfCreation(entity.getDataTimeStampOfCreation());
        return tempStorage;
    }

    private TempStorageEntity toEntity(TempStorage tempStorage) {
        TempStorageEntity entity = new TempStorageEntity();
        entity.setId(tempStorage.getId());
        entity.setKvObj(tempStorage.getKvObj());
        entity.setDataTimeStampOfCreation(tempStorage.getDataTimeStampOfCreation());
        return entity;
    }
}
