package com.railcab.ims.scanning.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.scanning.persistence.mongo.ScanEventDocument;

interface ScanEventMongoSpringRepository extends MongoRepository<ScanEventDocument, String> {
}
