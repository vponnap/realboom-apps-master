package com.railcab.ims.location.repository.mongo;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.location.persistence.mongo.LocationDocument;

interface LocationMongoSpringRepository extends MongoRepository<LocationDocument, String> {
    boolean existsBySiteIdAndCodeIgnoreCase(String siteId, String code);

    boolean existsByParentIdIsNullAndCodeIgnoreCase(String code);

    List<LocationDocument> findBySiteId(String siteId);

    List<LocationDocument> findByParentId(String parentId);

    List<LocationDocument> findByParentIdIsNull();
}
