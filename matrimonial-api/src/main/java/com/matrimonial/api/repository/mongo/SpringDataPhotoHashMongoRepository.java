package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.PhotoHashDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataPhotoHashMongoRepository extends MongoRepository<PhotoHashDocument, String> {
    List<PhotoHashDocument> findByTenantIdAndBand0(String tenantId, int band0, org.springframework.data.domain.Pageable pageable);

    List<PhotoHashDocument> findByTenantIdAndBand1(String tenantId, int band1, org.springframework.data.domain.Pageable pageable);

    List<PhotoHashDocument> findByTenantIdAndBand2(String tenantId, int band2, org.springframework.data.domain.Pageable pageable);

    List<PhotoHashDocument> findByTenantIdAndBand3(String tenantId, int band3, org.springframework.data.domain.Pageable pageable);

}
