package com.railcab.ims.item.repository.mongo;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.item.persistence.mongo.ItemDocument;

interface ItemMongoSpringRepository extends MongoRepository<ItemDocument, String> {
    Optional<ItemDocument> findBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCase(String sku);
}
