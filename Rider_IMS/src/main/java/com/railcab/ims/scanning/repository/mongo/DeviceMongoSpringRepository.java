package com.railcab.ims.scanning.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.scanning.persistence.mongo.DeviceDocument;

interface DeviceMongoSpringRepository extends MongoRepository<DeviceDocument, String> {
}
