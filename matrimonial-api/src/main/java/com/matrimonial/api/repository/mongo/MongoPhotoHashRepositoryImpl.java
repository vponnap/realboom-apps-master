package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.*;
import com.matrimonial.api.repository.PhotoHashRepository;
import com.matrimonial.api.repository.mapper.PhotoHashMapper;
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
public class MongoPhotoHashRepositoryImpl implements PhotoHashRepository {

    private final SpringDataPhotoHashMongoRepository repository;
    private final PhotoHashMapper mapper;

    @Override
    public PhotoHash save(PhotoHash photoHash) {
        return mapper.toDomain(repository.save(mapper.toDocument(photoHash)));
    }

    @Override
    public Optional<PhotoHash> findById(String id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<PhotoHash> findCandidates(String tenantId, int band0, int band1, int band2, int band3) {
        var page = PageRequest.of(0, 500);
        return java.util.stream.Stream.of(
                        repository.findByTenantIdAndBand0(tenantId, band0, page), repository.findByTenantIdAndBand1(tenantId, band1, page),
                        repository.findByTenantIdAndBand2(tenantId, band2, page), repository.findByTenantIdAndBand3(tenantId, band3, page))
                .flatMap(List::stream).map(mapper::toDomain)
                .collect(java.util.stream.Collectors.toMap(PhotoHash::getId, h -> h, (a, b) -> a, java.util.LinkedHashMap::new))
                .values().stream().toList();
    }
}
